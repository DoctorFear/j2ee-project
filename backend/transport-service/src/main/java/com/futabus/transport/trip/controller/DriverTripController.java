package com.futabus.transport.trip.controller;

import com.futabus.transport.common.response.ApiResponse;
import com.futabus.transport.trip.dto.response.DriverTripScheduleResponse;
import com.futabus.transport.trip.service.DriverTripService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.util.StringUtils;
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
            JwtAuthenticationToken authentication
    ) {
        boolean admin = isAdmin(authentication);
        Map<String, Object> profile = driverTripService.getDriverProfile(
                admin ? driverId : null, admin && StringUtils.hasText(phone) ? phone : verifiedPhone(authentication)
        );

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
            @RequestParam(defaultValue = "true") boolean includeStopCounts,
            JwtAuthenticationToken authentication
    ) {
        boolean admin = isAdmin(authentication);
        List<DriverTripScheduleResponse> trips = driverTripService.getDriverTrips(
                admin ? driverId : null,
                admin && StringUtils.hasText(phone) ? phone : verifiedPhone(authentication),
                date,
                includeStopCounts
        );

        return ApiResponse.<List<DriverTripScheduleResponse>>builder()
                .success(true)
                .data(trips)
                .build();
    }

    @PutMapping("/{code}/status")
    public ApiResponse<DriverTripScheduleResponse> updateTripStatus(
            @PathVariable("code") String tripCode,
            @RequestParam String status,
            JwtAuthenticationToken authentication
    ) {
        DriverTripScheduleResponse response = driverTripService.updateTripStatus(
                tripCode, status, isAdmin(authentication), verifiedPhone(authentication)
        );

        return ApiResponse.<DriverTripScheduleResponse>builder()
                .success(true)
                .data(response)
                .build();
    }

    private boolean isAdmin(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_Admin".equals(authority.getAuthority()));
    }

    private String verifiedPhone(JwtAuthenticationToken authentication) {
        Jwt jwt = authentication.getToken();
        String phone = jwt.getClaimAsString("phone");
        return StringUtils.hasText(phone)
                ? phone
                : driverTripService.deriveSeedPhoneFromUsername(jwt.getClaimAsString("unique_name"));
    }
}
