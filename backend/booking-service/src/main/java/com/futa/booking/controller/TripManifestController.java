package com.futa.booking.controller;

import com.futa.booking.dto.ApiResponse;
import com.futa.booking.dto.TripManifestResponse;
import com.futa.booking.service.TripManifestService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TripManifestController {
    TripManifestService manifests;

    @GetMapping("/api/trips/{tripId}/manifest")
    public ApiResponse<TripManifestResponse> findByTripId(@PathVariable long tripId) {
        return ApiResponse.of(manifests.findByTripId(tripId));
    }
}
