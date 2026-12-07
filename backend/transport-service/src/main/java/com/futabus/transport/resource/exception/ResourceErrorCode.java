package com.futabus.transport.resource.exception;

import com.futabus.transport.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ResourceErrorCode implements ErrorCode {
    TRANSPORT_VEHICLE_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy xe."
    ),
    TRANSPORT_VEHICLE_LAYOUT_IN_USE(
            HttpStatus.CONFLICT,
            "Không thể đổi loại hoặc sức chứa của xe đang gắn với chuyến đã công bố hoặc đang chạy."
    ),
    TRANSPORT_VEHICLE_IN_USE(
            HttpStatus.CONFLICT,
            "Xe đã được phân công cho một chuyến."
    ),
    TRANSPORT_DRIVER_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy tài xế."
    ),
    TRANSPORT_DRIVER_IN_USE(
            HttpStatus.CONFLICT,
            "Tài xế đã được phân công cho một chuyến."
    ),
    ;

    private final HttpStatus status;
    private final String message;
}
