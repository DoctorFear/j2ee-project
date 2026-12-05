// API danh sách đón/trả khách, tra cứu và xác thực soát vé cho tài xế
package com.futa.booking.controller;

import com.futa.booking.dto.driver.*;
import com.futa.booking.service.DriverCheckInService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/driver/trips")
@RequiredArgsConstructor
public class DriverCheckInController {

    private final DriverCheckInService checkInService;

    /**
     * GET /api/driver/trips/{code}/passengers: Lấy danh sách hành khách theo chuyến
     */
    @GetMapping("/{code}/passengers")
    public ResponseEntity<?> getPassengers(
            @PathVariable("code") String tripCode,
            @AuthenticationPrincipal Jwt jwt
    ) {
        String role = jwt != null ? jwt.getClaimAsString("role") : null;
        String tokenValue = jwt != null ? jwt.getTokenValue() : null;
        List<DriverPassengerResponse> passengers = checkInService.getTripPassengers(tripCode, role, tokenValue);
        return ResponseEntity.ok(Map.of("success", true, "data", passengers));
    }

    /**
     * GET /api/driver/trips/{code}/summary: Lấy tiến độ lên xe và danh sách hành khách
     */
    @GetMapping("/{code}/summary")
    public ResponseEntity<?> getTripSummary(
            @PathVariable("code") String tripCode,
            @AuthenticationPrincipal Jwt jwt
    ) {
        String role = jwt != null ? jwt.getClaimAsString("role") : null;
        String tokenValue = jwt != null ? jwt.getTokenValue() : null;
        DriverTripSummaryResponse summary = checkInService.getTripSummary(tripCode, role, tokenValue);
        return ResponseEntity.ok(Map.of("success", true, "data", summary));
    }

    /**
     * GET /api/driver/trips/{code}/tickets/{ticketCode}: Tra cứu thông tin vé
     */
    @GetMapping("/{code}/tickets/{ticketCode}")
    public ResponseEntity<?> lookupTicket(
            @PathVariable("code") String tripCode,
            @PathVariable("ticketCode") String ticketCode,
            @AuthenticationPrincipal Jwt jwt
    ) {
        try {
            String role = jwt != null ? jwt.getClaimAsString("role") : null;
            String tokenValue = jwt != null ? jwt.getTokenValue() : null;
            DriverPassengerResponse ticket = checkInService.lookupTicket(tripCode, ticketCode, role, tokenValue);
            return ResponseEntity.ok(Map.of("success", true, "data", ticket));
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("success", false, "message", e.getReason() != null ? e.getReason() : "Không có quyền thực hiện!"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    /**
     * POST /api/driver/trips/{code}/check-in: Quét mã QR, mã vé hoặc 4 số cuối SĐT để soát vé
     */
    @PostMapping("/{code}/check-in")
    public ResponseEntity<?> checkIn(
            @PathVariable("code") String tripCode,
            @RequestBody CheckInRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        try {
            String driverId = jwt != null && jwt.getSubject() != null ? jwt.getSubject() : "driver-system";
            String role = jwt != null ? jwt.getClaimAsString("role") : null;
            String tokenValue = jwt != null ? jwt.getTokenValue() : null;

            CheckInResponse response = checkInService.checkIn(
                    tripCode, request, driverId, role, tokenValue
            );
            return ResponseEntity.ok(response);
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("success", false, "message", e.getReason() != null ? e.getReason() : "Không có quyền thực hiện!"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    /**
     * POST /api/driver/trips/{code}/passengers/{ticketCode}/toggle: Đổi trạng thái 1 chạm thủ công
     */
    @PostMapping("/{code}/passengers/{ticketCode}/toggle")
    public ResponseEntity<?> toggleBoarded(
            @PathVariable("code") String tripCode,
            @PathVariable("ticketCode") String ticketCode,
            @AuthenticationPrincipal Jwt jwt
    ) {
        try {
            String driverId = jwt != null && jwt.getSubject() != null ? jwt.getSubject() : "driver-system";
            String role = jwt != null ? jwt.getClaimAsString("role") : null;
            String tokenValue = jwt != null ? jwt.getTokenValue() : null;

            DriverPassengerResponse res = checkInService.toggleBoarded(
                    tripCode, ticketCode, driverId, role, tokenValue
            );
            return ResponseEntity.ok(Map.of("success", true, "data", res));
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("success", false, "message", e.getReason() != null ? e.getReason() : "Không có quyền thực hiện!"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
        }
    }
}
