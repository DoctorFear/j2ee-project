using System;
using System.Text;
using Microsoft.Extensions.Configuration;
using Microsoft.IdentityModel.Tokens;

namespace AuthService.Api.Security;

public sealed class AccessTokenSettings
{
    public AccessTokenSettings(IConfiguration configuration)
    {
        var secret = configuration["AUTH_JWT_SECRET"] ?? configuration["JwtSettings:Secret"];
        if (string.IsNullOrWhiteSpace(secret) || Encoding.UTF8.GetByteCount(secret) < 32)
        {
            throw new InvalidOperationException(
                "AUTH_JWT_SECRET hoặc JwtSettings:Secret cần được cấu hình với ít nhất 32 byte UTF-8.");
        }

        Issuer = configuration["AUTH_JWT_ISSUER"] ?? configuration["JwtSettings:Issuer"] ?? "FutaBusAuthApi";
        Audience = configuration["AUTH_JWT_AUDIENCE"] ?? configuration["JwtSettings:Audience"] ?? "FutaBusClient";
        if (string.IsNullOrWhiteSpace(Issuer) || string.IsNullOrWhiteSpace(Audience))
        {
            throw new InvalidOperationException("Issuer và audience của JWT không được để trống.");
        }

        SigningKey = new SymmetricSecurityKey(Encoding.UTF8.GetBytes(secret));
    }

    public SymmetricSecurityKey SigningKey { get; }
    public string Issuer { get; }
    public string Audience { get; }
}
