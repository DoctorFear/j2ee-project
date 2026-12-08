package com.futa.booking.dto;

public record StopCount(
        String stationId,
        Integer stopOrder,
        long pickupCount,
        long dropOffCount
) {
}
