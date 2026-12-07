// Tạo thanh toán và phát hành vé theo kết quả đã xác minh
package com.futa.booking.service;

import com.futa.booking.client.PayOSClient;
import com.futa.booking.client.TransportClient;
import com.futa.booking.dto.Journey;
import com.futa.booking.entity.Booking;
import com.futa.booking.entity.Payment;
import com.futa.booking.entity.PaymentMethod;
import com.futa.booking.exception.BusinessException;
import com.futa.booking.repository.BookingRepository;
import com.futa.booking.repository.PaymentRepository;
import com.futa.booking.repository.SeatReservationRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Service
@RequiredArgsConstructor
// Các lượt chờ khóa kho phải đọc được giao dịch vừa hoàn tất.
@Transactional(isolation = Isolation.READ_COMMITTED)
public class PaymentService {
    // Tách mã mới khỏi dải mã đã tạo từ hash int của đơn và thời gian mili giây.
    private static final long PAYOS_ORDER_CODE_BASE = 3_000_000_000_000_000L;
    private static final long MAX_PAYOS_ORDER_CODE = 9_007_199_254_740_991L;

    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final SeatReservationRepository seats;
    private final InventoryService inventory;
    private final TicketService tickets;
    private final PayOSClient payOSClient;
    private final TransportClient transport;
    private final CatalogService catalog;
    private final EntityManager entityManager;
    private final ObjectMapper mapper;

    // Giữ lại payment và mã của đơn nếu PayOS chưa trả được link.
    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = BusinessException.class)
    public Payment start(String bookingId, String userId) {
        Booking before = bookings.findById(bookingId)
                .filter(booking -> booking.getUserId().equals(userId))
                .orElseThrow(() -> error("Không tìm thấy đơn đặt vé."));
        inventory.lock(before.getTripCode());
        Booking booking = bookings.lock(bookingId).orElseThrow();
        entityManager.refresh(booking, LockModeType.PESSIMISTIC_WRITE);
        if (!"HELD".equals(booking.getStatus()) || !booking.getExpiresAt().isAfter(Instant.now())) {
            throw paymentWindowClosed();
        }
        tripPaymentConflict(booking).ifPresent(conflict -> {
            throw conflict;
        });

        Payment payment = payments.findByBookingId(bookingId).orElseGet(() -> createPayment(booking));
        if (payments.countByRequestId(payment.getRequestId()) != 1) {
            throw error("Mã giao dịch thanh toán bị trùng và cần đối soát.");
        }
        if (payment.getPayUrl() == null) {
            long code = parseOrderCode(payment);
            try {
                var link = payOSClient.create(payment, code);
                payment.setPayosCheckoutAttempted(true);
                payment.setPayUrl(link.checkoutUrl());
                payment.setQrCodeUrl(link.qrCode());
            } catch (BusinessException exception) {
                // PayOS có thể đã tạo link dù yêu cầu bị mất phản hồi.
                if ("PAYMENT_NOT_CONFIGURED".equals(exception.getCode()) && payment.hasPayosCheckout()) {
                    throw payosCheckoutStarted();
                }
                if (!"PAYMENT_NOT_CONFIGURED".equals(exception.getCode())) {
                    payment.setPayosCheckoutAttempted(true);
                }
                throw exception;
            }
        }
        return payment;
    }

    private Payment createPayment(Booking booking) {
        var payment = new Payment();
        payment.setId("PAY-" + booking.getId());
        payment.setBookingId(booking.getId());
        // Cột request_id bắt buộc có giá trị ngay khi thêm dòng để lấy order_sequence.
        payment.setRequestId(payment.getId());
        payment.setAmount(booking.getAmount());
        payment.setStatus("PENDING");
        payment.setPaymentMethod(PaymentMethod.PAYOS);
        entityManager.persist(payment);
        entityManager.flush();

        if (payment.getOrderSequence() > MAX_PAYOS_ORDER_CODE - PAYOS_ORDER_CODE_BASE) {
            throw new IllegalStateException("Đã hết dải mã giao dịch PayOS.");
        }
        payment.setRequestId(Long.toString(PAYOS_ORDER_CODE_BASE + payment.getOrderSequence()));
        return payment;
    }

    private long parseOrderCode(Payment payment) {
        try {
            return Long.parseLong(payment.getRequestId());
        } catch (NumberFormatException exception) {
            throw error("Mã giao dịch không dùng được với PayOS.");
        }
    }

    void closeCheckout(Booking booking) {
        payments.findByBookingId(booking.getId())
                .filter(payment -> "PENDING".equals(payment.getStatus()))
                .ifPresent(payment -> {
                    if (!payment.hasPayosCheckout() || cancelProviderCheckout(payment)) {
                        payment.setStatus(booking.getStatus());
                    }
                });
    }

    private boolean cancelProviderCheckout(Payment payment) {
        if (payments.countByRequestId(payment.getRequestId()) != 1) {
            return false;
        }
        try {
            return payOSClient.cancelPaymentLink(Long.parseLong(payment.getRequestId()), "Don giu cho da dong");
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    // Đối chiếu trực tiếp với PayOS khi Webhook chưa về
    public void reconcile(String id) {
        var payment = payments.findById(id).orElse(null);
        if (payment == null || !payment.hasPayosCheckout()
                || (!"PENDING".equals(payment.getStatus()) && !isSimulatedSuccess(payment))) {
            return;
        }

        try {
            long orderCode = Long.parseLong(payment.getRequestId());
            if (payments.countByRequestId(payment.getRequestId()) != 1) {
                log.warn("Bỏ qua đối chiếu PayOS do mã giao dịch bị trùng, paymentId={}", id);
                return;
            }
            var info = payOSClient.getPaymentLinkInformation(orderCode);
            if ("PAID".equals(info.status())) {
                recordSuccess(payment.getBookingId(), info.amount(), payment.getRequestId(), PaymentMethod.PAYOS);
            } else if ("PENDING".equals(payment.getStatus())) {
                reconcileClosedBooking(payment, info.status());
            }
        } catch (NumberFormatException ignored) {
            // Các giao dịch có mã cũ không phải số không thuộc PayOS.
        } catch (Exception exception) {
            log.warn("Đối chiếu PayOS thất bại, paymentId={}: {}", id, exception.getMessage());
        }
    }

    private void reconcileClosedBooking(Payment payment, String providerStatus) {
        var booking = bookings.findById(payment.getBookingId()).orElseThrow();
        if (!"CANCELLED".equals(booking.getStatus()) && !"EXPIRED".equals(booking.getStatus())) {
            return;
        }

        inventory.lockTrip(booking.getTripCode());
        entityManager.refresh(booking, LockModeType.PESSIMISTIC_WRITE);
        entityManager.refresh(payment, LockModeType.PESSIMISTIC_WRITE);
        if ("PENDING".equals(payment.getStatus())
                && ("CANCELLED".equals(booking.getStatus()) || "EXPIRED".equals(booking.getStatus()))
                && ("CANCELLED".equals(providerStatus) || "EXPIRED".equals(providerStatus)
                        || cancelProviderCheckout(payment))) {
            payment.setStatus(booking.getStatus());
        }
    }

    // Giả lập thanh toán thành công trong môi trường test mà không cần chuyển tiền thật
    public Booking simulateSuccess(String bookingId, String userId) {
        var owned = bookings.findById(bookingId)
                .filter(booking -> booking.getUserId().equals(userId))
                .orElseThrow(() -> error("Không tìm thấy đơn đặt vé."));
        var payment = payments.findByBookingId(owned.getId())
                .orElseThrow(() -> error("Không tìm thấy giao dịch thanh toán cho đơn này."));
        recordSuccess(owned.getId(), payment.getAmount().longValueExact(),
                "SIM-" + owned.getId(), PaymentMethod.SIMULATED);
        return bookings.findById(owned.getId()).orElseThrow();
    }

    private void recordSuccess(String bookingId, long amountPaid, String providerTxnId, PaymentMethod method) {
        var before = payments.findByBookingId(bookingId)
                .orElseThrow(() -> error("Không tìm thấy giao dịch."));
        var oldBooking = bookings.findById(before.getBookingId()).orElseThrow();
        inventory.lock(oldBooking.getTripCode());
        var booking = bookings.lock(oldBooking.getId()).orElseThrow();
        var payment = payments.lock(before.getId()).orElseThrow();
        entityManager.refresh(booking, LockModeType.PESSIMISTIC_WRITE);
        entityManager.refresh(payment, LockModeType.PESSIMISTIC_WRITE);

        boolean simulated = method == PaymentMethod.SIMULATED;
        boolean payosAfterSimulation = !simulated && isSimulatedSuccess(payment);
        if (!payosAfterSimulation && "SUCCESS".equals(payment.getStatus())
                && (!simulated || "PAID".equals(booking.getStatus()))) {
            return;
        }
        if (simulated && !"PENDING".equals(payment.getStatus())) {
            throw paymentWindowClosed();
        }
        if ("REVIEW_REQUIRED".equals(payment.getStatus())) {
            return;
        }

        if (payment.getAmount().compareTo(BigDecimal.valueOf(amountPaid)) != 0) {
            throw error("Số tiền giao dịch không khớp.");
        }

        if (payosAfterSimulation) {
            // Đơn cũ đã có kết quả phát vé. Ghi nhận tiền thật để đối soát riêng.
            recordPayment(payment, providerTxnId, method);
            payment.setStatus("REVIEW_REQUIRED");
            return;
        }

        // Giữ khóa kho trong lúc xác minh chuyến và phát vé.
        var held = seats.findByBookingId(booking.getId()).stream()
                .filter(seat -> "HELD".equals(seat.getStatus()))
                .toList();
        boolean canIssue = "HELD".equals(booking.getStatus())
                && booking.getExpiresAt().isAfter(Instant.now())
                && held.size() == booking.getSeatCodes().split(",").length;
        if (simulated && !canIssue) {
            throw paymentWindowClosed();
        }
        var tripConflict = canIssue ? tripPaymentConflict(booking) : Optional.<BusinessException>empty();
        boolean holdStillValid = canIssue && booking.getExpiresAt().isAfter(Instant.now());
        if (simulated) {
            if (!holdStillValid) {
                throw paymentWindowClosed();
            }
            if (tripConflict.isPresent()) {
                throw tripConflict.get();
            }
            if (payment.hasPayosCheckout()) {
                throw payosCheckoutStarted();
            }
        }

        recordPayment(payment, providerTxnId, method);

        if (!holdStillValid || tripConflict.isPresent()) {
            payment.setStatus("REVIEW_REQUIRED");
            booking.setStatus("PAYMENT_REVIEW");
            seats.deleteByBookingIdAndStatus(booking.getId(), "HELD");
            return;
        }

        payment.setStatus("SUCCESS");
        booking.setStatus("PAID");
        held.forEach(seat -> seat.setStatus("SOLD"));
        tickets.issue(booking);
    }

    private boolean isSimulatedSuccess(Payment payment) {
        return "SUCCESS".equals(payment.getStatus()) && payment.getPaymentMethod() == PaymentMethod.SIMULATED;
    }

    private void recordPayment(Payment payment, String providerTxnId, PaymentMethod method) {
        payment.setPaymentMethod(method);
        payment.setProviderTxnId(providerTxnId != null ? providerTxnId : payment.getRequestId());
        payment.setCompletedAt(Instant.now());
    }

    // Tiếp nhận và xử lý Webhook từ PayOS
    public void notifyPayOS(JsonNode body) {
        if (body == null) {
            return;
        }
        try {
            var data = payOSClient.verifyWebhook(body);
            if (data == null) {
                return;
            }
            var matches = payments.findTop2ByRequestId(Long.toString(data.orderCode()));
            if (matches.size() > 1) {
                log.warn("Bỏ qua webhook PayOS do mã giao dịch cũ bị trùng, orderCode={}", data.orderCode());
            }
            if (matches.size() == 1) {
                recordSuccess(matches.getFirst().getBookingId(), data.amount(), data.reference(), PaymentMethod.PAYOS);
            }
        } catch (Exception exception) {
            if (exception instanceof BusinessException business && business.getStatus() == HttpStatus.SERVICE_UNAVAILABLE) {
                throw business;
            }
            // Cho phép PayOS kiểm tra định tuyến bằng payload thử.
            log.warn("Bỏ qua Webhook PayOS: {}", exception.getMessage());
        }
    }

    private Optional<BusinessException> tripPaymentConflict(Booking booking) {
        var trip = transport.findTrip(booking.getTripCode())
                .filter(result -> !result.path("status").asText("").isBlank())
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.SERVICE_UNAVAILABLE, "TRANSPORT_UNAVAILABLE", "Không xác minh được chuyến xe."));
        String status = trip.path("status").asText();
        if ("CANCELLED".equals(status)) {
            return Optional.of(new BusinessException(HttpStatus.CONFLICT, "TRIP_CANCELLED", "Chuyến xe đã bị hủy."));
        }
        if ("COMPLETED".equals(status)) {
            return Optional.of(new BusinessException(HttpStatus.CONFLICT, "TRIP_COMPLETED", "Chuyến xe đã hoàn tất."));
        }
        if (!trip.path("dispatchReady").asBoolean(false)) {
            return Optional.of(new BusinessException(HttpStatus.CONFLICT, "TRIP_NOT_DISPATCHABLE",
                    "Chuyến xe chưa đủ điều kiện điều hành. Vui lòng thử lại sau."));
        }
        var validSeats = catalog.currentSeatLayout(trip).stream()
                .map(Journey.Seat::code)
                .collect(Collectors.toSet());
        if (!Arrays.stream(booking.getSeatCodes().split(",")).allMatch(validSeats::contains)) {
            return Optional.of(new BusinessException(HttpStatus.CONFLICT, "SEAT_LAYOUT_CHANGED",
                    "Sơ đồ ghế đã thay đổi. Vui lòng chọn lại ghế."));
        }
        return segmentPaymentConflict(booking, trip);
    }

    private Optional<BusinessException> segmentPaymentConflict(Booking booking, JsonNode trip) {
        var stops = catalog.currentStops(trip);
        // Dùng các mốc đã lưu của đơn để xác định đúng lần xe ghé qua mỗi trạm.
        var snapshot = mapper.readValue(booking.getTripSnapshot(), Journey.class);
        var origin = bookedStop(stops, booking.getOriginId(), snapshot.departureAt(), booking.getPickupAt());
        var destination = bookedStop(stops, booking.getDestinationId(), snapshot.departureAt(), booking.getArrivalAt());
        if (!CatalogService.allowsSegment(origin, destination)) {
            return Optional.of(new BusinessException(HttpStatus.CONFLICT, "INVALID_SEGMENT",
                    "Điểm đón trả của đơn không còn phục vụ hành khách."));
        }
        if ("RUNNING".equals(trip.path("status").asText())) {
            Instant departure;
            try {
                departure = catalog.instant(trip.path("actualDepartureAt").asText(""));
            } catch (DateTimeException exception) {
                throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "TRANSPORT_UNAVAILABLE",
                        "Không xác minh được giờ xuất bến thực tế của chuyến xe.");
            }
            var pickup = departure.plusSeconds(origin.offsetMinutes() * 60L);
            if (!pickup.isAfter(Instant.now())) {
                return Optional.of(new BusinessException(HttpStatus.CONFLICT, "PICKUP_PASSED",
                        "Chuyến xe đã qua giờ đón tại điểm đón của đơn."));
            }
        }
        return Optional.empty();
    }

    private Journey.Stop bookedStop(List<Journey.Stop> stops, String stationId, Instant departure, Instant bookedAt) {
        return stops.stream()
                .filter(stop -> stop.stationId().equals(stationId))
                // MySQL lưu mốc đặt vé với độ chính xác micro giây.
                .filter(stop -> Duration.between(CatalogService.stopTime(departure, stop), bookedAt)
                        .abs().compareTo(Duration.ofNanos(1000)) < 0)
                .findFirst()
                .orElse(null);
    }

    private BusinessException payosCheckoutStarted() {
        return new BusinessException(HttpStatus.CONFLICT, "PAYOS_CHECKOUT_STARTED",
                "Đơn đã mở phiên PayOS hoặc đang chờ xác minh phiên PayOS.");
    }

    private BusinessException paymentWindowClosed() {
        return error("Phiên giữ chỗ đã hết hạn hoặc không thể thanh toán.");
    }

    private BusinessException error(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "PAYMENT_CONFLICT", message);
    }
}
