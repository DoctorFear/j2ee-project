package com.futabus.transport.statistics.exception;

import com.futabus.transport.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TripStatisticErrorCode implements ErrorCode {
    TRANSPORT_TRIP_STATISTIC_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy thống kê của chuyến xe."
    ),
    TRANSPORT_TRIP_STATISTIC_INVALID_DATE_RANGE(
            HttpStatus.BAD_REQUEST,
            "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc."
    ),
    ;

    private final HttpStatus status;
    private final String message;
}
