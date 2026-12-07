// Lưu và khóa phiên thanh toán khi nhận callback
package com.futa.booking.repository;

import com.futa.booking.entity.Payment;
import com.futa.booking.entity.PaymentMethod;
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

  @Query("""
          select p.id from Payment p
          where (p.payosCheckoutAttempted = true or (p.payUrl is not null and p.payUrl <> ''))
            and (p.status = 'PENDING' or (p.status = 'SUCCESS' and p.paymentMethod = :simulated))
          order by p.id
          """)
  List<String> findPayosReconciliationIds(@Param("simulated") PaymentMethod simulated);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.id=:id")
  Optional<Payment> lock(@Param("id") String id);
}
