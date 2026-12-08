// Thông tin vé và hành trình đã chốt khi thanh toán
package com.futa.booking.dto;

import com.futa.booking.entity.PaymentMethod;
import java.math.BigDecimal;
import java.time.Instant;

public record TicketView(
    String code,
    String bookingId,
    String tripCode,
    String seatCode,
    String originId,
    String destinationId,
    Contact passenger,
    BigDecimal fare,
    BigDecimal fee,
    PaymentMethod paymentMethod,
    String status,
    String paymentStatus,
    String tripStatus,
    Instant tripStatusObservedAt,
    boolean tripStatusVerified,
    String qrToken,
    Journey trip,
    Instant pickupAt,
    Instant arrivalAt,
    Integer pickupStopOrder,
    Integer dropOffStopOrder,
    Instant estimatedPickupAt,
    Instant estimatedDropOffAt
) {
  public record Contact(
      String name,
      String phone,
      String email
  ) {}
}
