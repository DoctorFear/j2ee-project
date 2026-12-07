using System.ComponentModel.DataAnnotations;
using AuthService.Api.Dtos.Common;
using UserEntity = AuthService.Api.Entities.User;

namespace AuthService.Api.Dtos.User;

public class UpdateProfileRequestDto
{
    [Required(ErrorMessage = "Họ và tên không được để trống.")]
    [StringLength(100, ErrorMessage = "Họ và tên tối đa 100 ký tự.")]
    public string FullName { get; set; } = string.Empty;

    [Required(ErrorMessage = "Email không được để trống.")]
    [EmailAddress(ErrorMessage = "Địa chỉ email không đúng định dạng.")]
    [StringLength(UserEntity.EmailMaxLength, ErrorMessage = "Email tối đa {1} ký tự.")]
    public string Email { get; set; } = string.Empty;

    [RegularExpression(PhoneNumberFormat.VietnameseMobile, ErrorMessage = "Số điện thoại phải có 10 chữ số chuẩn Việt Nam.")]
    public string? PhoneNumber { get; set; }
}
