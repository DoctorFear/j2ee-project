using System;
using System.Threading.Tasks;
using Microsoft.Extensions.Configuration;
using Microsoft.EntityFrameworkCore;
using MySql.Data.MySqlClient;
using AuthService.Api.Dtos.Auth;
using AuthService.Api.Dtos.Common;
using AuthService.Api.Entities;
using AuthService.Api.Repositories;

namespace AuthService.Api.Services;

public class AuthenticationService : IAuthService
{
    public const string GoogleHttpClient = "GoogleTokenInfo";

    private const int DuplicateEntry = 1062;

    private readonly IUserRepository _userRepository;
    private readonly IPasswordHasher _passwordHasher;
    private readonly ITokenService _tokenService;
    private readonly IEmailService _emailService;
    private readonly IConfiguration _configuration;
    private readonly IHttpClientFactory _httpClientFactory;

    public AuthenticationService(
        IUserRepository userRepository,
        IPasswordHasher passwordHasher,
        ITokenService tokenService,
        IEmailService emailService,
        IConfiguration configuration,
        IHttpClientFactory httpClientFactory)
    {
        _userRepository = userRepository;
        _passwordHasher = passwordHasher;
        _tokenService = tokenService;
        _emailService = emailService;
        _configuration = configuration;
        _httpClientFactory = httpClientFactory;
    }

    public async Task<ApiResponse<RegisterResponseDto>> RegisterAsync(RegisterRequestDto request)
    {
        var conflict = await FindRegistrationConflictAsync(request);
        if (conflict != null)
        {
            return ApiResponse<RegisterResponseDto>.Fail(conflict);
        }

        var passwordHash = _passwordHasher.HashPassword(request.Password);

        var user = new User
        {
            Username = request.Username.Trim(),
            Email = request.Email.Trim().ToLower(),
            FullName = request.FullName.Trim(),
            PhoneNumber = request.PhoneNumber?.Trim(),
            PasswordHash = passwordHash,
            Role = UserRole.Member
        };

        await _userRepository.AddAsync(user);
        try
        {
            await _userRepository.SaveChangesAsync();
        }
        catch (DbUpdateException exception)
            when (exception.InnerException is MySqlException { Number: DuplicateEntry })
        {
            // Một yêu cầu khác có thể đã đăng ký giữa bước kiểm tra và bước lưu.
            conflict = await FindRegistrationConflictAsync(request);
            if (conflict == null)
            {
                throw;
            }

            return ApiResponse<RegisterResponseDto>.Fail(conflict);
        }

        var response = new RegisterResponseDto
        {
            UserId = user.Id,
            Username = user.Username,
            Email = user.Email,
            FullName = user.FullName,
            Role = user.Role.ToString(),
            CreatedAt = user.CreatedAt
        };

        return ApiResponse<RegisterResponseDto>.Ok(response, "Đăng ký tài khoản thành công!");
    }

    private async Task<string?> FindRegistrationConflictAsync(RegisterRequestDto request)
    {
        if (await _userRepository.ExistsByUsernameAsync(request.Username))
        {
            return "Tên đăng nhập đã tồn tại trên hệ thống.";
        }

        if (await _userRepository.ExistsByEmailAsync(request.Email))
        {
            return "Email này đã được sử dụng bởi tài khoản khác.";
        }

        return null;
    }

    public async Task<ApiResponse<LoginResponseDto>> LoginAsync(LoginRequestDto request)
    {
        var identifier = request.Username.Trim();
        var user = identifier.Contains('@')
            ? await _userRepository.GetByEmailAsync(identifier) ?? await _userRepository.GetByUsernameAsync(identifier)
            : await _userRepository.GetByUsernameAsync(identifier) ?? await _userRepository.GetByEmailAsync(identifier);

        if (user == null || string.IsNullOrEmpty(user.PasswordHash) || !_passwordHasher.VerifyPassword(request.Password, user.PasswordHash))
        {
            return ApiResponse<LoginResponseDto>.Fail("Tên đăng nhập, email hoặc mật khẩu không chính xác.");
        }

        var refreshToken = _tokenService.GenerateRefreshToken();
        user.RefreshToken = refreshToken;
        user.RefreshTokenExpiryTime = DateTime.UtcNow.AddDays(3);
        await _userRepository.SaveChangesAsync();

        var accessToken = _tokenService.GenerateAccessToken(user);

        var response = new LoginResponseDto
        {
            UserId = user.Id,
            Username = user.Username,
            Email = user.Email,
            FullName = user.FullName,
            Role = user.Role.ToString(),
            HasPassword = user.HasPassword,
            AccessToken = accessToken,
            RefreshToken = refreshToken
        };

        return ApiResponse<LoginResponseDto>.Ok(response, "Đăng nhập thành công!");
    }

    public async Task<ApiResponse<LoginResponseDto>> RefreshTokenAsync(string incomingRefreshToken)
    {
        var user = await _userRepository.GetByRefreshTokenAsync(incomingRefreshToken);

        if (user == null || user.RefreshTokenExpiryTime <= DateTime.UtcNow)
        {
            return ApiResponse<LoginResponseDto>.Fail("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
        }

        var newRefreshToken = _tokenService.GenerateRefreshToken();
        user.RefreshToken = newRefreshToken;
        user.RefreshTokenExpiryTime = DateTime.UtcNow.AddDays(3);
        await _userRepository.SaveChangesAsync();

        var newAccessToken = _tokenService.GenerateAccessToken(user);

        var response = new LoginResponseDto
        {
            UserId = user.Id,
            Username = user.Username,
            Email = user.Email,
            FullName = user.FullName,
            Role = user.Role.ToString(),
            HasPassword = user.HasPassword,
            AccessToken = newAccessToken,
            RefreshToken = newRefreshToken
        };

        return ApiResponse<LoginResponseDto>.Ok(response, "Làm mới phiên thành công!");
    }

    public async Task<ApiResponse<bool>> ForgotPasswordAsync(ForgotPasswordRequestDto request)
    {
        if (string.IsNullOrWhiteSpace(request.Email))
        {
            return ApiResponse<bool>.Fail("Email không được để trống.");
        }

        var user = await _userRepository.GetByEmailAsync(request.Email);

        if (user == null || !user.Email.Equals(request.Email.Trim(), StringComparison.OrdinalIgnoreCase))
        {
            return ApiResponse<bool>.Ok(true, "Nếu thông tin chính xác, liên kết đặt lại mật khẩu đã được gửi về email của bạn.");
        }

        var resetToken = Guid.NewGuid().ToString("N");
        user.PasswordResetToken = resetToken;
        user.ResetTokenExpires = DateTime.UtcNow.AddMinutes(15);
        await _userRepository.SaveChangesAsync();

        try
        {
            var frontendUrl = _configuration["FrontendUrl"] ?? "http://localhost:5173";
            var resetLink = $"{frontendUrl.TrimEnd('/')}/reset-password?token={resetToken}";
            var emailBody = $"<p>Chào <b>{user.FullName}</b>,</p>" +
                            $"<p>Bạn vừa yêu cầu khôi phục mật khẩu tài khoản FutaBus. Vui lòng nhấn vào liên kết bên dưới để đặt lại mật khẩu (liên kết có hiệu lực trong 15 phút):</p>" +
                            $"<p><a href='{resetLink}' style='background:#f97316;color:#fff;padding:10px 16px;text-decoration:none;border-radius:6px;display:inline-block;'>Đặt lại mật khẩu</a></p>" +
                            $"<p>Nếu bạn không gửi yêu cầu này, vui lòng bỏ qua email.</p>";

            await _emailService.SendEmailAsync(user.Email, "Khôi phục mật khẩu FutaBus", emailBody);
        }
        catch (Exception)
        {
            return ApiResponse<bool>.Fail("Lỗi gián đoạn dịch vụ gửi email. Vui lòng thử lại sau.");
        }

        return ApiResponse<bool>.Ok(true, "Liên kết đặt lại mật khẩu đã được gửi về email của bạn. Vui lòng kiểm tra hộp thư.");
    }

    public async Task<ApiResponse<bool>> ResetPasswordAsync(ResetPasswordRequestDto request)
    {
        var user = await _userRepository.GetByResetTokenAsync(request.Token);
        if (user == null || user.ResetTokenExpires < DateTime.UtcNow)
        {
            return ApiResponse<bool>.Fail("Mã xác nhận đã hết hạn hoặc không hợp lệ. Vui lòng gửi lại yêu cầu.");
        }

        if (string.IsNullOrWhiteSpace(request.NewPassword) || request.NewPassword.Length < 6)
        {
            return ApiResponse<bool>.Fail("Mật khẩu mới phải có tối thiểu 6 ký tự.");
        }

        if (request.NewPassword != request.ConfirmPassword)
        {
            return ApiResponse<bool>.Fail("Mật khẩu xác nhận không trùng khớp.");
        }

        user.PasswordHash = _passwordHasher.HashPassword(request.NewPassword);
        user.HasPassword = true;
        user.PasswordResetToken = null;
        user.ResetTokenExpires = null;
        user.UpdatedAt = DateTime.UtcNow;

        await _userRepository.SaveChangesAsync();

        return ApiResponse<bool>.Ok(true, "Đặt lại mật khẩu thành công! Vui lòng đăng nhập lại.");
    }

    public async Task<ApiResponse<LoginResponseDto>> GoogleLoginAsync(GoogleLoginRequestDto request)
    {
        var clientId = _configuration["Google:ClientId"]?.Trim();
        if (string.IsNullOrEmpty(clientId))
        {
            return ApiResponse<LoginResponseDto>.Fail("Đăng nhập Google chưa được cấu hình.");
        }

        using var http = _httpClientFactory.CreateClient(GoogleHttpClient);
        var endpoint = $"https://oauth2.googleapis.com/tokeninfo?id_token={Uri.EscapeDataString(request.IdToken)}";
        System.Text.Json.JsonDocument tokenInfo;
        try
        {
            using var response = await http.GetAsync(endpoint);
            if (!response.IsSuccessStatusCode)
            {
                return ApiResponse<LoginResponseDto>.Fail("Google ID Token không hợp lệ hoặc đã hết hạn từ máy chủ Google.");
            }

            await using var content = await response.Content.ReadAsStreamAsync();
            tokenInfo = await System.Text.Json.JsonDocument.ParseAsync(content);
        }
        catch (Exception exception) when (exception is HttpRequestException
            or TaskCanceledException or System.Text.Json.JsonException)
        {
            return ApiResponse<LoginResponseDto>.Fail("Không thể xác minh Google ID Token. Vui lòng thử lại.");
        }

        using var document = tokenInfo;
        var root = document.RootElement;
        if (root.ValueKind != System.Text.Json.JsonValueKind.Object
            || !root.TryGetProperty("aud", out var audience)
            || audience.ValueKind != System.Text.Json.JsonValueKind.String
            || !string.Equals(audience.GetString(), clientId, StringComparison.Ordinal))
        {
            return ApiResponse<LoginResponseDto>.Fail("Google ID Token không được cấp cho ứng dụng FUTA.");
        }

        var googleId = root.TryGetProperty("sub", out var subEl) ? subEl.GetString() : null;
        var email = root.TryGetProperty("email", out var emailEl) ? emailEl.GetString() : null;
        var fullName = root.TryGetProperty("name", out var nameEl) ? nameEl.GetString() : null;
        var emailVerified = root.TryGetProperty("email_verified", out var verEl) &&
            (verEl.ValueKind == System.Text.Json.JsonValueKind.True || (verEl.ValueKind == System.Text.Json.JsonValueKind.String && verEl.GetString() == "true"));

        if (string.IsNullOrEmpty(googleId) || string.IsNullOrEmpty(email) || !emailVerified)
            return ApiResponse<LoginResponseDto>.Fail("Tài khoản Google chưa xác minh email.");

        if (email.Length > User.EmailMaxLength)
            return ApiResponse<LoginResponseDto>.Fail($"Email tối đa {User.EmailMaxLength} ký tự.");

        var (user, error) = await ResolveGoogleAccountAsync(googleId, email, fullName);
        if (user == null)
        {
            return ApiResponse<LoginResponseDto>.Fail(error!);
        }

        // 5. Tạo token và trả về
        var refreshToken = _tokenService.GenerateRefreshToken();
        user.RefreshToken = refreshToken;
        user.RefreshTokenExpiryTime = DateTime.UtcNow.AddDays(3);
        await _userRepository.SaveChangesAsync();

        var accessToken = _tokenService.GenerateAccessToken(user);

        return ApiResponse<LoginResponseDto>.Ok(new LoginResponseDto
        {
            UserId = user.Id,
            Username = user.Username,
            Email = user.Email,
            FullName = user.FullName,
            Role = user.Role.ToString(),
            HasPassword = user.HasPassword,
            AccessToken = accessToken,
            RefreshToken = refreshToken
        }, "Đăng nhập Google thành công!");
    }

    private async Task<(User? User, string? Error)> ResolveGoogleAccountAsync(
        string googleId,
        string email,
        string? fullName
    )
    {
        for (var attempt = 0; attempt < 3; attempt++)
        {
            var user = await _userRepository.GetByGoogleIdAsync(googleId)
                ?? await _userRepository.GetByEmailAsync(email);
            if (user is { Role: not UserRole.Member })
            {
                return (null, "Tài khoản Quản trị và Tài xế phải đăng nhập bằng Tên đăng nhập hệ thống để đảm bảo bảo mật.");
            }

            if (user?.GoogleId != null)
            {
                return user.GoogleId == googleId
                    ? (user, null)
                    : (null, "Email này đã được liên kết với một tài khoản Google khác.");
            }

            if (user != null)
            {
                try
                {
                    if (await _userRepository.TryLinkGoogleAsync(user, googleId))
                    {
                        return (user, null);
                    }
                }
                catch (MySqlException exception) when (exception.Number == DuplicateEntry)
                {
                    _userRepository.Detach(user);
                }

                continue;
            }

            var username = await _userRepository.GenerateUniqueUsernameAsync(email.Split('@')[0]);
            user = new User
            {
                Username = username,
                Email = email.Trim().ToLower(),
                FullName = fullName ?? username,
                GoogleId = googleId,
                Role = UserRole.Member
            };

            await _userRepository.AddAsync(user);
            try
            {
                await _userRepository.SaveChangesAsync();
                return (user, null);
            }
            catch (DbUpdateException exception)
                when (exception.InnerException is MySqlException { Number: DuplicateEntry })
            {
                // Đọc lại tài khoản thắng tranh chấp hoặc chọn username khác ở lượt tiếp theo.
                _userRepository.Detach(user);
            }
        }

        return (null, "Tài khoản vừa thay đổi. Vui lòng đăng nhập Google lại.");
    }

    public async Task<ApiResponse<bool>> LogoutAsync(int userId)
    {
        var user = await _userRepository.GetByIdAsync(userId);
        if (user == null)
        {
            return ApiResponse<bool>.Fail("Không tìm thấy người dùng.");
        }

        user.RefreshToken = null;
        user.RefreshTokenExpiryTime = null;
        await _userRepository.SaveChangesAsync();

        return ApiResponse<bool>.Ok(true, "Đăng xuất thành công.");
    }
}
