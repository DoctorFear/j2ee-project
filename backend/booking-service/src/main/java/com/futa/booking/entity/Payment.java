// Phiên thanh toán và kết quả đối soát
package com.futa.booking.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;
import org.hibernate.annotations.Generated;

@Entity
@Table(name = "payments")
@Getter
@Setter
@NoArgsConstructor
public class Payment {
  @Id private String id;

  @Setter(AccessLevel.NONE)
  @Generated
  @Column(nullable = false, insertable = false, updatable = false)
  private Long orderSequence;

  @Column(nullable = false, unique = true)
  private String bookingId;

  @Column(nullable = false)
  private String requestId;

  @Column(nullable = false, precision = 15, scale = 0)
  private BigDecimal amount;

  @Column(nullable = false)
  private String status;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private PaymentMethod paymentMethod;

  @Column(unique = true)
  private String providerTxnId;

  @Column(length = 4000)
  private String payUrl;

  @Column(nullable = false)
  private boolean payosCheckoutAttempted;

  @Column(length = 4000)
  private String qrCodeUrl;

  private Instant completedAt;
  public boolean hasPayosCheckout() {
    return payosCheckoutAttempted || (payUrl != null && !payUrl.isBlank());
  }

}
