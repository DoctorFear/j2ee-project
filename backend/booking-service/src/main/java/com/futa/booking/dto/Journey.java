// Thông tin chuyến và cấu hình ghế dùng cho giao diện đặt vé
package com.futa.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record Journey(
        String code,
        String routeName,
        Instant departureAt,
        Instant arrivalAt,
        String status,
        String saleStatus,
        BigDecimal ticketPrice,
        List<Stop> stops,
        List<Station> stations,
        Vehicle vehicle,
        List<String> soldSeats,
        List<String> heldSeats,
        boolean bookable,
        Instant estimatedDepartureAt,
        Instant estimatedArrivalAt
) {
    public Optional<Stop> findStopAt(String stationId, Instant scheduledAt) {
        if (stops == null) {
            return Optional.empty();
        }

        var visits = stops.stream()
                .filter(stop -> Objects.equals(stationId, stop.stationId()))
                .toList();
        if (visits.size() == 1) {
            return Optional.of(visits.getFirst());
        }

        return visits.stream()
                .filter(stop -> departureAt != null
                        && departureAt.plusSeconds(stop.offsetMinutes() * 60L).equals(scheduledAt))
                .findFirst();
    }

    public String stationLabel(String stationId, Instant scheduledAt) {
        var station = stations.stream()
                .filter(candidate -> candidate.id().equals(stationId))
                .findFirst();
        if (station.isEmpty()) {
            return stationId;
        }

        String address = findStopAt(stationId, scheduledAt)
                .map(Stop::address)
                .orElse(station.get().address());
        return address == null || address.isBlank()
                ? station.get().name()
                : station.get().name() + " - " + address;
    }

    public record Stop(
            String stationId,
            int order,
            BigDecimal distanceKm,
            int offsetMinutes,
            boolean active,
            boolean allowPickup,
            boolean allowDropOff,
            String address
    ) {
    }

    public record Station(
            String id,
            String name,
            String province,
            String address
    ) {
    }

    public record Seat(
            String code,
            String deck,
            int row,
            String position
    ) {
    }

    public record Vehicle(
            String id,
            String name,
            List<Seat> seats
    ) {
    }
}
