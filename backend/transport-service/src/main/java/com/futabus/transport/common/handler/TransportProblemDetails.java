package com.futabus.transport.common.handler;

import com.futabus.transport.common.exception.ErrorCode;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

final class TransportProblemDetails {
    private TransportProblemDetails() {
    }

    static ProblemDetail create(HttpStatusCode status, ErrorCode code) {
        return create(status, code, code.getMessage());
    }

    static ProblemDetail create(HttpStatusCode status, ErrorCode code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(switch (status.value()) {
            case 400 -> "Yêu cầu không hợp lệ";
            case 401 -> "Cần đăng nhập";
            case 403 -> "Không có quyền truy cập";
            case 404 -> "Không tìm thấy dữ liệu";
            case 405 -> "Phương thức HTTP không được hỗ trợ";
            case 406 -> "Định dạng phản hồi không được hỗ trợ";
            case 409 -> "Xung đột dữ liệu";
            case 413 -> "Nội dung yêu cầu vượt quá giới hạn";
            case 415 -> "Định dạng nội dung không được hỗ trợ";
            case 500 -> "Lỗi máy chủ";
            case 503 -> "Dịch vụ tạm thời không khả dụng";
            default -> "Không thể xử lý yêu cầu";
        });
        problem.setProperty("errorCode", code.name());
        return problem;
    }
}
