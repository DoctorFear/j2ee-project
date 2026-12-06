// Đồng bộ thao tác giữ và bán ghế theo từng chuyến
package com.futa.booking.service;

import com.futa.booking.repository.SeatReservationRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class InventoryService {
    private final JdbcTemplate jdbc;
    private final SeatReservationRepository seats;

    public void lockTrip(String code) {
        // Lấy khóa ghi ngay cả khi dòng kho đã tồn tại. Khóa giữ đến cuối giao dịch.
        jdbc.update("""
                INSERT INTO trip_inventory (trip_code) VALUES (?)
                ON DUPLICATE KEY UPDATE trip_code = trip_code
                """, code);
    }

    public void lock(String code) {
        lockTrip(code);
        seats.deleteByTripCodeAndStatusAndExpiresAtBefore(code, "HELD", Instant.now());
        seats.flush();
    }
}
