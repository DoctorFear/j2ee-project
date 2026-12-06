// Tra cứu và giải phóng ghế theo chuyến hoặc đơn
package com.futa.booking.repository;

import com.futa.booking.entity.SeatReservation;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SeatReservationRepository extends JpaRepository<SeatReservation, Long> {
    boolean existsByTripCodeAndStatusAndExpiresAtAfter(String tripCode, String status, java.time.Instant time);

  List<SeatReservation> findByTripCode(String tripCode);

  List<SeatReservation> findByBookingId(String bookingId);

  Optional<SeatReservation> findByBookingIdAndSeatCodeAndStatus(
      String bookingId, String seatCode, String status);

  void deleteByBookingIdAndStatus(String bookingId, String status);

  void deleteByTripCodeAndStatusAndExpiresAtBefore(
      String tripCode, String status, java.time.Instant time);
}
