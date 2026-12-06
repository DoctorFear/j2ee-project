// Khóa dữ liệu tồn ghế của chuyến trong giao dịch
package com.futa.booking.repository;

import com.futa.booking.entity.TripInventory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TripInventoryRepository extends JpaRepository<TripInventory, String> {
}
