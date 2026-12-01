package com.futa.booking.service;

import com.futa.booking.client.TransportClient;
import com.futa.booking.dto.Journey;
import com.futa.booking.dto.TripManifestResponse;
import com.futa.booking.entity.SeatReservation;
import com.futa.booking.repository.SeatReservationRepository;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TripManifestService {
    TransportClient transport;
    CatalogService catalog;
    DriverCheckInService checkInService;
    SeatReservationRepository reservations;

    @Transactional(readOnly = true)
    public TripManifestResponse findByTripId(long tripId) {
        var trip = transport.detail("trips", tripId);
        var vehicleId = trip.path("vehicleId");
        List<Journey.Seat> seats = vehicleId.isNumber()
                ? catalog.seatLayout(trip, transport.detail("vehicles", vehicleId.asLong()))
                : List.of();

        String tripCode = trip.path("code").asText();
        var passengers = checkInService.getTripPassengers(tripCode).stream()
                .sorted(Comparator.comparing(passenger -> passenger.getSeatCode()))
                .toList();

        Instant now = Instant.now();
        List<String> heldSeats = reservations.findByTripCode(tripCode).stream()
                .filter(seat -> "HELD".equals(seat.getStatus()) && seat.getExpiresAt().isAfter(now))
                .map(SeatReservation::getSeatCode)
                .toList();

        return new TripManifestResponse(seats, heldSeats, passengers);
    }
}
