// Lịch gửi email vé sau giao dịch thanh toán
package com.futa.booking.scheduler;

import com.futa.booking.entity.PaymentMethod;
import com.futa.booking.service.MailService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BookingJobs {
  private final MailService mail;
  private final com.futa.booking.service.BookingService bookings;
  private final com.futa.booking.repository.BookingRepository repository;
  private final com.futa.booking.repository.RefundRepository refunds;
  private final com.futa.booking.service.RefundService refundService;
  private final com.futa.booking.repository.PaymentRepository payments;
  private final com.futa.booking.service.PaymentService paymentService;

  @Scheduled(fixedDelay = 30000)
  public void sendTickets() {
    mail.deliverPending();
  }

  // Nhả ghế của các đơn giữ chỗ quá hạn
  @Scheduled(fixedDelay = 30000)
  public void expire() {
    for (var booking : repository.findByStatusAndExpiresAtBefore("HELD", java.time.Instant.now()))
      bookings.expire(booking.getId());
  }

  // Đối soát các yêu cầu hoàn tiền chưa kết thúc
  @Scheduled(fixedDelay = 30000)
  public void refunds() {
    for (var refund :
            refunds.findTop10ByStatusAndNextAttemptAtBeforeOrderByRequestedAt(
                    "PENDING", java.time.Instant.now())) refundService.process(refund.getTicketCode());
  }

  // Tra cứu giao dịch chưa nhận được Webhook từ PayOS (5 giây/lần để cập nhật nhanh khi chạy local)
  @Scheduled(fixedDelay = 5000)
  public void payments() {
    for (String id : payments.findPayosReconciliationIds(PaymentMethod.SIMULATED)) {
      paymentService.reconcile(id);
    }
  }
}