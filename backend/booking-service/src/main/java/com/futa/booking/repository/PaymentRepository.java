// Lưu và khóa phiên thanh toán khi nhận callback
package com.futa.booking.repository;

import com.futa.booking.entity.Payment;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, String> {
  Optional<Payment> findByBookingId(String bookingId);

  List<Payment> findByBookingIdIn(Collection<String> bookingIds);

  List<Payment> findTop2ByRequestId(String requestId);

  long countByRequestId(String requestId);

  List<Payment> findByStatusAndPayosCheckoutAttemptedTrueOrderById(String status);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.id=:id")
  Optional<Payment> lock(@Param("id") String id);
}
