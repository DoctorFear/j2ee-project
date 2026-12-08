using System.Collections.Generic;
using System.Threading.Tasks;
using Microsoft.EntityFrameworkCore;
using AuthService.Api.Entities;
using AuthService.Api.Services;

namespace AuthService.Api.Data.Seed;

public static class DatabaseSeeder
{
    private const int TimetableDriverOffset = 100;
    // Transport tạo bốn tài xế cho mỗi khung giờ trong 18 khung giờ.
    private const int TimetableDriverCount = 72;
    private static readonly string[] TimetablePhonePrefixes = ["0903", "0909", "0912", "0938", "0977", "0987", "0913", "0942"];
    private static readonly string[] FamilyNames = ["Nguyễn", "Trần", "Lê", "Phạm", "Huỳnh", "Võ", "Đặng", "Bùi", "Đỗ", "Hồ"];
    private static readonly string[] MiddleNames = ["Văn", "Hữu", "Minh", "Quốc", "Thanh", "Đức", "Công", "Ngọc"];
    private static readonly string[] GivenNames = ["Hùng", "Nam", "Sơn", "Thành", "Hải", "Phúc", "Tuấn", "Long", "Khoa", "Dũng", "Trung", "Hiếu"];

    public static async Task SeedAsync(AuthDbContext context, IPasswordHasher passwordHasher)
    {
        var seedUsers = new List<User>
        {
            // 5 Tài khoản Quản trị viên (Admin) - Mật khẩu: Admin@123
            new User
            {
                Username = "admin",
                Email = "admin@futabus.vn",
                FullName = "Quản trị viên Hệ thống (Admin 1)",
                PhoneNumber = "0901234501",
                PasswordHash = passwordHasher.HashPassword("Admin@123"),
                Role = UserRole.Admin
            },
            new User
            {
                Username = "admin2",
                Email = "admin2@futabus.vn",
                FullName = "Quản trị viên Điều phối 2",
                PhoneNumber = "0901234502",
                PasswordHash = passwordHasher.HashPassword("Admin@123"),
                Role = UserRole.Admin
            },
            new User
            {
                Username = "admin3",
                Email = "admin3@futabus.vn",
                FullName = "Quản trị viên Giám sát 3",
                PhoneNumber = "0901234503",
                PasswordHash = passwordHasher.HashPassword("Admin@123"),
                Role = UserRole.Admin
            },
            new User
            {
                Username = "admin4",
                Email = "admin4@futabus.vn",
                FullName = "Quản trị viên Vận hành 4",
                PhoneNumber = "0901234504",
                PasswordHash = passwordHasher.HashPassword("Admin@123"),
                Role = UserRole.Admin
            },
            new User
            {
                Username = "admin5",
                Email = "admin5@futabus.vn",
                FullName = "Quản trị viên Báo cáo 5",
                PhoneNumber = "0901234505",
                PasswordHash = passwordHasher.HashPassword("Admin@123"),
                Role = UserRole.Admin
            },

            // 5 Tài khoản Khách hàng (Member) - Mật khẩu: Member@123
            new User
            {
                Username = "member1",
                Email = "member1@futabus.vn",
                FullName = "Khách hàng Nguyễn Văn An",
                PhoneNumber = "0902345601",
                PasswordHash = passwordHasher.HashPassword("Member@123"),
                Role = UserRole.Member
            },
            new User
            {
                Username = "member2",
                Email = "member2@futabus.vn",
                FullName = "Khách hàng Trần Thị Bình",
                PhoneNumber = "0902345602",
                PasswordHash = passwordHasher.HashPassword("Member@123"),
                Role = UserRole.Member
            },
            new User
            {
                Username = "member3",
                Email = "member3@futabus.vn",
                FullName = "Khách hàng Lê Hoàng Cường",
                PhoneNumber = "0902345603",
                PasswordHash = passwordHasher.HashPassword("Member@123"),
                Role = UserRole.Member
            },
            new User
            {
                Username = "member4",
                Email = "member4@futabus.vn",
                FullName = "Khách hàng Phạm Thu Duyên",
                PhoneNumber = "0902345604",
                PasswordHash = passwordHasher.HashPassword("Member@123"),
                Role = UserRole.Member
            },
            new User
            {
                Username = "member5",
                Email = "member5@futabus.vn",
                FullName = "Khách hàng Vũ Đức Em",
                PhoneNumber = "0902345605",
                PasswordHash = passwordHasher.HashPassword("Member@123"),
                Role = UserRole.Member
            }
        };

        // Đồng bộ đầy đủ 40 tài khoản Tài xế (driver1..driver40) khớp 100% với 20 chuyến SEED-01..SEED-20 bên Transport Service
        // Mật khẩu dùng chung: Driver@123
        var driverNames = new[]
        {
            "Nguyễn Văn Minh", "Trần Quốc Hùng", "Lê Hoàng Nam", "Phạm Thanh Sơn",
            "Võ Đức Thành", "Đặng Văn Hải", "Bùi Hữu Phúc", "Nguyễn Minh Tuấn"
        };
        var driverPasswordHash = passwordHasher.HashPassword("Driver@123");
        for (int index = 0; index < 40; index++)
        {
            int num = index + 1;
            seedUsers.Add(new User
            {
                Username = $"driver{num}",
                Email = $"driver{num}@futabus.vn",
                FullName = $"{driverNames[index % driverNames.Length]} {(index / 8) + 1}",
                PhoneNumber = $"0909{num:D6}",
                PasswordHash = driverPasswordHash,
                Role = UserRole.Driver
            });
        }

        for (int index = TimetableDriverOffset; index < TimetableDriverOffset + TimetableDriverCount; index++)
        {
            int num = index + 1;
            // Cùng quy tắc với số điện thoại của tài xế FUTA trong Transport.
            int phoneSuffix = (index * 7919 + 123457) % 900000 + 100000;
            string familyName = FamilyNames[index % FamilyNames.Length];
            string middleName = MiddleNames[(index / 3) % MiddleNames.Length];
            string givenName = GivenNames[(index * 5 + index / 12) % GivenNames.Length];
            seedUsers.Add(new User
            {
                Username = $"driver{num}",
                Email = $"driver{num}@futabus.vn",
                FullName = $"{familyName} {middleName} {givenName}",
                PhoneNumber = $"{TimetablePhonePrefixes[index % TimetablePhonePrefixes.Length]}{phoneSuffix:D6}",
                PasswordHash = driverPasswordHash,
                Role = UserRole.Driver
            });
        }

        bool hasChanges = false;
        foreach (var user in seedUsers)
        {
            var existing = await context.Users.FirstOrDefaultAsync(u => u.Username == user.Username);
            if (existing == null)
            {
                await context.Users.AddAsync(user);
                hasChanges = true;
            }
            else if (user.Role == UserRole.Driver && existing.Role == UserRole.Driver &&
                     (existing.FullName != user.FullName || existing.PhoneNumber != user.PhoneNumber))
            {
                existing.FullName = user.FullName;
                existing.PhoneNumber = user.PhoneNumber;
                hasChanges = true;
            }
        }

        if (hasChanges)
        {
            await context.SaveChangesAsync();
        }
    }
}
