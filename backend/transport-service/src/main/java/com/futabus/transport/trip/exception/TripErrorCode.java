package com.futabus.transport.trip.exception;

import com.futabus.transport.common.exception.ErrorCode;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public enum TripErrorCode implements ErrorCode {
    TRANSPORT_TRIP_DRIVER_LICENSE_EXPIRED(
            HttpStatus.CONFLICT,
            "Giấy phép lái xe hết hạn trước ngày khởi hành."
    ),
    TRANSPORT_TRIP_CODE_EXISTS(
            HttpStatus.CONFLICT,
            "Mã chuyến xe đã tồn tại."
    ),
    TRANSPORT_TRIP_TRANSITION_INVALID(
            HttpStatus.CONFLICT,
            "Trạng thái hiện tại của chuyến xe không cho phép thao tác này."
    ),
    TRANSPORT_TRIP_VEHICLE_REQUIRED(
            HttpStatus.CONFLICT,
            "Hãy phân công xe đang hoạt động trước khi phát hành chuyến."
    ),
    TRANSPORT_TRIP_VEHICLE_CHANGE_BLOCKED(
            HttpStatus.CONFLICT,
            "Chỉ có thể đổi xe trước khi chuyến được mở bán."
    ),
    TRANSPORT_TRIP_PRIMARY_REQUIRED(
            HttpStatus.CONFLICT,
            "Chuyến xe phải có một tài xế chính."
    ),
    TRANSPORT_TRIP_PRIMARY_EXISTS(
            HttpStatus.CONFLICT,
            "Chuyến xe đã có tài xế chính."
    ),
    TRANSPORT_TRIP_DRIVER_INELIGIBLE(
            HttpStatus.CONFLICT,
            "Tài xế phải có hồ sơ đang hoạt động."
    ),
    TRANSPORT_TRIP_DISPATCH_CONFLICT(
            HttpStatus.CONFLICT,
            "Xe hoặc tài xế đã được phân công cho chuyến khác trùng lịch."
    ),
    TRANSPORT_TRIP_INVALID_ESTIMATE(
            HttpStatus.BAD_REQUEST,
            "Giờ đến dự kiến phải sau giờ khởi hành."
    ),
    TRANSPORT_TRIP_SALE_TRANSITION_INVALID(
            HttpStatus.CONFLICT,
            "Không thể chuyển sang trạng thái bán vé đã chọn."
    ),
    TRANSPORT_TRIP_NO_FUTURE_PICKUP(
            HttpStatus.CONFLICT,
            "Chuyến xe không còn điểm đón hợp lệ để mở bán."
    ),
    TRANSPORT_TRIP_PRICE_TOO_LOW(
            HttpStatus.CONFLICT,
            "Giá vé phải từ 1.000 đồng để mở bán."
    ),
    TRANSPORT_TRIP_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy chuyến xe."
    ),
    TRANSPORT_TRIP_CODE_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy chuyến xe theo mã đã cung cấp."
    ),
    TRANSPORT_TRIP_INVALID_SCHEDULE(
            HttpStatus.BAD_REQUEST,
            "Giờ đến phải sau giờ khởi hành."
    ),
    TRANSPORT_TRIP_INVALID_STATUS(
            HttpStatus.BAD_REQUEST,
            "Trạng thái chuyến xe không hợp lệ."
    ),
    TRANSPORT_TRIP_PAGE_OFFSET_OUT_OF_RANGE(
            HttpStatus.BAD_REQUEST,
            "Vị trí phân trang vượt giới hạn hỗ trợ. Hãy giảm số trang hoặc kích thước trang."
    ),
    TRANSPORT_TRIP_HAS_DRIVERS(
            HttpStatus.CONFLICT,
            "Hãy gỡ phân công tài xế trước khi xóa chuyến xe."
    ),
    TRANSPORT_TRIP_HAS_BOOKED_SEATS(
            HttpStatus.CONFLICT,
            "Chuyến đã có vé còn hiệu lực. Có thể tạm dừng bán nếu chuyến đang mở bán."
    ),
    TRANSPORT_TRIP_CANCEL_SALES_OPEN(
            HttpStatus.CONFLICT,
            "Hãy tạm dừng hoặc đóng bán trước khi hủy chuyến."
    ),
    TRANSPORT_TRIP_HAS_RESERVATIONS(
            HttpStatus.CONFLICT,
            "Chuyến còn ghế đang giữ hoặc vé còn hiệu lực."
    ),
    TRANSPORT_BOOKED_SEATS_UNAVAILABLE(
            HttpStatus.SERVICE_UNAVAILABLE,
            "Chưa kiểm tra được số vé đã đặt. Vui lòng thử lại."
    ),
    TRANSPORT_TRIP_DRIVER_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy phân công tài xế của chuyến xe."
    ),
    TRANSPORT_TRIP_DRIVER_ALREADY_ASSIGNED(
            HttpStatus.CONFLICT,
            "Tài xế đã được phân công cho chuyến xe này."
    ),
    ;

    HttpStatus status;
    String message;
}
