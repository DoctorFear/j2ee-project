package com.futabus.transport.trip.controller;

import com.futabus.transport.common.response.ApiResponse;
import com.futabus.transport.trip.dto.response.DriverTripScheduleResponse;
import com.futabus.transport.trip.service.DriverTripService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/driver/trips")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DriverTripController {
    DriverTripService driverTripService;

    @GetMapping("/profile")
    public ApiResponse<Map<String, Object>> getDriverProfile(
            @RequestParam(required = false) Long driverId,
            @RequestParam(required = false) String phone,
            @AuthenticationPrincipal Jwt jwt
    ) {
        String verifiedPhone = resolveVerifiedPhone(jwt, phone);
        Map<String, Object> profile = driverTripService.getDriverProfile(driverId, verifiedPhone);

        return ApiResponse.<Map<String, Object>>builder()
                .success(true)
                .data(profile)
                .build();
    }

    @GetMapping
    public ApiResponse<List<DriverTripScheduleResponse>> getDriverTrips(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long driverId,
            @RequestParam(required = false) String phone,
            @AuthenticationPrincipal Jwt jwt
    ) {
        String verifiedPhone = resolveVerifiedPhone(jwt, phone);
        List<DriverTripScheduleResponse> trips = driverTripService.getDriverTrips(driverId, verifiedPhone, date);

        return ApiResponse.<List<DriverTripScheduleResponse>>builder()
                .success(true)
                .data(trips)
                .build();
    }

    @PutMapping("/{code}/status")
    public ApiResponse<DriverTripScheduleResponse> updateTripStatus(
            @PathVariable("code") String tripCode,
            @RequestParam String status,
            @AuthenticationPrincipal Jwt jwt
    ) {
        String role = jwt != null ? jwt.getClaimAsString("role") : null;
        String jwtPhone = jwt != null ? jwt.getClaimAsString("phone") : null;
        String username = jwt != null ? jwt.getClaimAsString("unique_name") : null;
        String email = jwt != null ? jwt.getClaimAsString("email") : null;

        DriverTripScheduleResponse response = driverTripService.updateTripStatus(
                tripCode, status, role, jwtPhone, username, email
        );

        return ApiResponse.<DriverTripScheduleResponse>builder()
                .success(true)
                .data(response)
                .build();
    }

    private String resolveVerifiedPhone(Jwt jwt, String requestPhone) {
        if (jwt == null) {
            return requestPhone;
        }
        String role = jwt.getClaimAsString("role");
        // Admin có thể tra cứu theo tham số phone truyền vào
        if ("Admin".equalsIgnoreCase(role) && requestPhone != null && !requestPhone.isBlank()) {
            return requestPhone;
        }
        String jwtPhone = jwt.getClaimAsString("phone");
        if (jwtPhone != null && !jwtPhone.isBlank()) {
            return jwtPhone;
        }
        String derived = driverTripService.deriveSeedPhoneFromIdentity(
                jwt.getClaimAsString("unique_name"),
                jwt.getClaimAsString("email")
        );
        return derived != null ? derived : requestPhone;
    }
}
