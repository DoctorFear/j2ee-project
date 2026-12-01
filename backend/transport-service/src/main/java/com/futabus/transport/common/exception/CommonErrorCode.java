package com.futabus.transport.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum CommonErrorCode implements ErrorCode {
    COMMON_BAD_REQUEST(
            HttpStatus.BAD_REQUEST,
            "Yêu cầu không hợp lệ."
    ),
    COMMON_VALIDATION_FAILED(
            HttpStatus.BAD_REQUEST,
            "Dữ liệu gửi lên không hợp lệ."
    ),
    COMMON_INVALID_JSON(
            HttpStatus.BAD_REQUEST,
            "Nội dung yêu cầu không đúng định dạng JSON hoặc chứa giá trị không hợp lệ."
    ),
    COMMON_INVALID_PARAMETER(
            HttpStatus.BAD_REQUEST,
            "Giá trị tham số không hợp lệ."
    ),
    COMMON_MISSING_PARAMETER(
            HttpStatus.BAD_REQUEST,
            "Thiếu tham số bắt buộc."
    ),
    COMMON_UNAUTHORIZED(
            HttpStatus.UNAUTHORIZED,
            "Vui lòng đăng nhập để tiếp tục."
    ),
    COMMON_FORBIDDEN(
            HttpStatus.FORBIDDEN,
            "Bạn không có quyền thực hiện thao tác này."
    ),
    COMMON_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy đường dẫn API."
    ),
    COMMON_METHOD_NOT_ALLOWED(
            HttpStatus.METHOD_NOT_ALLOWED,
            "Đường dẫn API này không hỗ trợ phương thức HTTP đã gửi."
    ),
    COMMON_NOT_ACCEPTABLE(
            HttpStatus.NOT_ACCEPTABLE,
            "Máy chủ không hỗ trợ định dạng phản hồi được yêu cầu."
    ),
    COMMON_UNSUPPORTED_MEDIA_TYPE(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE,
            "Máy chủ không hỗ trợ định dạng nội dung đã gửi."
    ),
    COMMON_DATA_CONFLICT(
            HttpStatus.CONFLICT,
            "Thao tác xung đột với dữ liệu hiện có hoặc dữ liệu đang được tham chiếu."
    ),
    COMMON_REQUEST_FAILED(
            HttpStatus.BAD_REQUEST,
            "Không thể xử lý yêu cầu."
    ),
    COMMON_INTERNAL_ERROR(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "Đã xảy ra lỗi khi xử lý yêu cầu. Vui lòng thử lại."
    ),
    ;

    private final HttpStatus status;
    private final String message;
}
