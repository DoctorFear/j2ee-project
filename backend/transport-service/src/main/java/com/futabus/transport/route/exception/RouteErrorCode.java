package com.futabus.transport.route.exception;

import com.futabus.transport.common.exception.ErrorCode;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public enum RouteErrorCode implements ErrorCode {
    TRANSPORT_ROUTE_PERIOD_OVERLAP(
            HttpStatus.CONFLICT,
            "Thời gian hiệu lực của các phiên bản cùng mã tuyến không được chồng lấn."
    ),
    TRANSPORT_ROUTE_PINNED(
            HttpStatus.CONFLICT,
            "Phiên bản tuyến đường này đang được một chuyến xe sử dụng."
    ),
    TRANSPORT_ROUTE_NOT_EFFECTIVE(
            HttpStatus.CONFLICT,
            "Tuyến đường phải đang hoạt động và còn hiệu lực vào giờ khởi hành."
    ),
    TRANSPORT_ROUTE_INVALID_ITINERARY(
            HttpStatus.BAD_REQUEST,
            "Thứ tự điểm dừng, quãng đường, thời gian tích lũy hoặc thiết lập đón trả khách của tuyến không hợp lệ."
    ),
    TRANSPORT_ROUTE_STOP_INVALID_ORIGIN(
            HttpStatus.BAD_REQUEST,
            "Quãng đường và thời gian tính từ điểm xuất phát tại điểm dừng đầu tiên phải bằng 0."
    ),
    TRANSPORT_SEGMENT_SAME_STATION(
            HttpStatus.BAD_REQUEST,
            "Trạm đi và trạm đến của chặng phải khác nhau."
    ),
    TRANSPORT_SEGMENT_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy chặng giữa hai trạm."
    ),
    TRANSPORT_ROUTE_ORDER_CHANGED(HttpStatus.CONFLICT, "Lộ trình đã thay đổi. Hãy tải lại trước khi sắp xếp."),
    TRANSPORT_ROUTE_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy tuyến đường."
    ),
    TRANSPORT_ROUTE_VERSION_EXISTS(
            HttpStatus.CONFLICT,
            "Phiên bản của mã tuyến này đã tồn tại."
    ),
    TRANSPORT_ROUTE_HAS_STOPS(
            HttpStatus.CONFLICT,
            "Hãy xóa các điểm dừng trước khi xóa tuyến đường."
    ),
    TRANSPORT_ROUTE_INVALID_EFFECTIVE_PERIOD(
            HttpStatus.BAD_REQUEST,
            "Thời điểm hết hiệu lực phải sau thời điểm bắt đầu hiệu lực."
    ),
    TRANSPORT_ROUTE_STOP_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy điểm dừng của tuyến đường."
    ),
    TRANSPORT_ROUTE_STOP_ORDER_EXISTS(
            HttpStatus.CONFLICT,
            "Thứ tự điểm dừng này đã được sử dụng trên tuyến đường."
    ),
    TRANSPORT_STATION_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy trạm."
    ),
    ;

    HttpStatus status;
    String message;
}
