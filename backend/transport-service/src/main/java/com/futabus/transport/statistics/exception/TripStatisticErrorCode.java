package com.futabus.transport.statistics.exception;

import com.futabus.transport.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TripStatisticErrorCode implements ErrorCode {
    TRANSPORT_TRIP_STATISTIC_STALE(HttpStatus.CONFLICT, "Số liệu đã thay đổi. Hãy tải lại bản thống kê."),
    TRANSPORT_TRIP_STATISTIC_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy thống kê của chuyến xe."
    ),
    TRANSPORT_TRIP_STATISTIC_INVALID_DATE_RANGE(
            HttpStatus.BAD_REQUEST,
            "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc."
    ),
    TRANSPORT_TRIP_STATISTIC_UNPUBLISHED_TRIP(
            HttpStatus.CONFLICT,
            "Chỉ ghi thống kê cho chuyến đã công bố."
    ),
    TRANSPORT_TRIP_STATISTIC_CAPACITY_EXCEEDED(
            HttpStatus.CONFLICT,
            "Số vé hợp lệ không được vượt sức chứa đã lưu của chuyến xe."
    ),
    TRANSPORT_TRIP_STATISTIC_REFUND_EXCEEDS_COLLECTION(
            HttpStatus.BAD_REQUEST,
            "Tiền hoàn không được vượt tiền đã thu."
    ),
    TRANSPORT_TRIP_STATISTIC_BOOKING_MANAGED(
            HttpStatus.CONFLICT,
            "Thống kê của chuyến xe đang được đồng bộ từ Booking."
    ),
    TRANSPORT_TRIP_STATISTIC_BOOKING_UNAVAILABLE(
            HttpStatus.SERVICE_UNAVAILABLE,
            "Chưa lấy được thống kê từ Booking."
    ),
    ;

    private final HttpStatus status;
    private final String message;
}
