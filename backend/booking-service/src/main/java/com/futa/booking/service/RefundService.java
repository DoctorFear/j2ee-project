// Xử lý hủy vé trước giờ xuất bến năm tiếng và hoàn tiền
package com.futa.booking.service;

import com.futa.booking.entity.PaymentMethod;
import com.futa.booking.entity.Refund;
import com.futa.booking.exception.BusinessException;
import com.futa.booking.repository.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RefundService {
  private final TicketService ticketService;
  private final TicketRepository tickets;
  private final RefundRepository refunds;
  private final PaymentRepository payments;
  private final SeatReservationRepository seats;
  private final InventoryService inventory;
  private final CatalogService catalog;
  private final jakarta.persistence.EntityManager entityManager;

  // Chốt thời điểm khách yêu cầu hủy theo giờ xuất bến của xe
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Refund request(String code, String userId) {
    var ticket = ticketService.owned(code, userId);
    inventory.lock(ticket.getTripCode());
    entityManager.refresh(ticket, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
    var existing = refunds.findById(code);
    if (existing.isPresent()) {
      return existing.get();
    }
    var trip = catalog.get(ticket.getTripCode());
    if (!ticket.getStatus().equals("PAID")
            || !trip.status().equals("SCHEDULED")
            || Instant.now().isAfter(trip.departureAt().minusSeconds(5 * 3600)))
      throw new BusinessException(
              HttpStatus.CONFLICT,
              "CANCELLATION_CLOSED",
              "Chỉ được hủy và hoàn vé khi còn ít nhất 5 tiếng trước giờ xe khởi hành.");
    // Vé khởi tạo không có giao dịch PayOS thực tế để yêu cầu hoàn tiền
    boolean seedPayment = payments.findByBookingId(ticket.getBookingId())
        .map(payment -> payment.getPaymentMethod() == PaymentMethod.SEED
            || (payment.getProviderTxnId() != null && payment.getProviderTxnId().startsWith("SEED-")))
        .orElse(false);
    if (seedPayment) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "SEED_PAYMENT",
          "Vé mẫu không hỗ trợ hoàn tiền. Hãy đặt vé mới và thanh toán giả lập để kiểm tra.");
    }
    var refund = new Refund();
    refund.setTicketCode(code);
    refund.setStatus("PENDING");
    Instant requestedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    refund.setRequestedAt(requestedAt);
    refund.setNextAttemptAt(requestedAt);
    return refunds.save(refund);
  }

  @Transactional(readOnly = true)
  public Refund status(String code, String userId) {
    ticketService.owned(code, userId);
    return refunds.findById(code).orElse(null);
  }

  // Hoàn vé mô phỏng trong cùng giao dịch với việc hủy vé và trả ghế
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void process(String code) {
    var ticket = tickets.findById(code).orElseThrow();
    inventory.lock(ticket.getTripCode());
    var refund = refunds.findById(code).orElseThrow();
    entityManager.refresh(ticket, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
    entityManager.refresh(refund, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
    if (!refund.getStatus().equals("PENDING")) {
      return;
    }
    refund.setAttempts(refund.getAttempts() + 1);

    boolean simulatedPayment = payments.findByBookingId(ticket.getBookingId())
        .filter(payment -> "SUCCESS".equals(payment.getStatus()))
        .map(payment -> payment.getPaymentMethod() == PaymentMethod.SIMULATED && !payment.hasPayosCheckout())
        .orElse(false);
    if (!simulatedPayment || !"PAID".equals(ticket.getStatus())) {
      refund.setStatus("REVIEW_REQUIRED");
      return;
    }

    var reservation = seats.findByBookingIdAndSeatCodeAndStatus(
        ticket.getBookingId(), ticket.getSeatCode(), "SOLD");
    if (reservation.isEmpty()) {
      refund.setStatus("REVIEW_REQUIRED");
      return;
    }

    seats.delete(reservation.get());
    ticket.setStatus("CANCELLED");
    ticket.setBoarded(false);
    ticket.setBoardedAt(null);
    ticket.setBoardedBy(null);
    refund.setStatus("SUCCESS");
  }
}
