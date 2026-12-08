// Cung cấp số vé, doanh thu và số khách tại trạm cho dịch vụ vận tải
package com.futa.booking.service;

import com.futa.booking.dto.*;
import com.futa.booking.entity.Ticket;
import com.futa.booking.repository.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookingIntegrationService {
  private final TicketRepository tickets;
  private final DriverCheckInService checkInService;
  private final SeatReservationRepository seats;
  private final InventoryService inventory;

  @Transactional
  public boolean hasReservations(String code) {
    inventory.lockTrip(code);
    return seats.existsByTripCodeAndStatusAndExpiresAtAfter(code, "HELD", Instant.now())
        || tickets.existsByTripCodeAndStatus(code, "PAID");
  }

  // Tổng hợp tiền đã thu và tiền đã hoàn riêng cho từng chuyến
  public List<TripSales> sales(List<String> codes) {
    var values = tickets.findByTripCodeIn(codes);
    return codes.stream()
        .distinct()
        .map(
            code -> {
              var items = values.stream().filter(t -> t.getTripCode().equals(code)).toList();
              BigDecimal gross =
                  items.stream().map(Ticket::getFare).reduce(BigDecimal.ZERO, BigDecimal::add);
              var cancelled =
                  items.stream().filter(t -> t.getStatus().equals("CANCELLED")).toList();
              BigDecimal refunded =
                  cancelled.stream().map(Ticket::getFare).reduce(BigDecimal.ZERO, BigDecimal::add);
              return new TripSales(
                  code,
                  items.size() - cancelled.size(),
                  cancelled.size(),
                  gross,
                  refunded,
                  gross.subtract(refunded));
            })
        .toList();
  }

  public List<StopCount> stops(String code) {
    var counts = new LinkedHashMap<StopVisit, long[]>();
    for (var passenger : checkInService.getTripPassengers(code)) {
      var pickup = new StopVisit(passenger.getPickupStationId(), passenger.getPickupStopOrder());
      var dropOff = new StopVisit(passenger.getDropOffStationId(), passenger.getDropOffStopOrder());
      if (pickup.stationId() != null) {
        counts.computeIfAbsent(pickup, ignored -> new long[2])[0]++;
      }
      if (dropOff.stationId() != null) {
        counts.computeIfAbsent(dropOff, ignored -> new long[2])[1]++;
      }
    }

    return counts.entrySet().stream()
        .map(entry -> new StopCount(
            entry.getKey().stationId(),
            entry.getKey().stopOrder(),
            entry.getValue()[0],
            entry.getValue()[1]))
        .toList();
  }

  private record StopVisit(
      String stationId,
      Integer stopOrder
  ) {
  }
}
