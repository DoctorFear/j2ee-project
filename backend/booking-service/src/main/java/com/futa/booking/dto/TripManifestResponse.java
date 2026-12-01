package com.futa.booking.dto;

import com.futa.booking.dto.driver.DriverPassengerResponse;

import java.util.List;

public record TripManifestResponse(
        List<Journey.Seat> seats,
        List<String> heldSeats,
        List<DriverPassengerResponse> passengers
) {
}
