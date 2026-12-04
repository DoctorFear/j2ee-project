package com.futabus.transport.trip.controller;

import com.futabus.transport.common.exception.BusinessException;
import com.futabus.transport.common.response.ApiResponse;
import com.futabus.transport.trip.client.BookingCountsClient;
import com.futabus.transport.trip.dto.request.TripCreationRequest;
import com.futabus.transport.trip.dto.request.TripOperations;
import com.futabus.transport.trip.dto.request.TripUpdateRequest;
import com.futabus.transport.trip.dto.response.TripResponse;
import com.futabus.transport.trip.dto.response.TripDriverResponse;
import com.futabus.transport.trip.enums.SaleStatus;
import com.futabus.transport.trip.enums.TripStatus;
import com.futabus.transport.trip.exception.TripErrorCode;
import com.futabus.transport.trip.service.TripDriverService;
import com.futabus.transport.trip.service.TripService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/trips")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TripController {
    TripService tripService;
    TripDriverService tripDriverService;
    BookingCountsClient bookingCountsClient;

    @PostMapping
    public ResponseEntity<ApiResponse<TripResponse>> create(
            @Valid @RequestBody TripCreationRequest request
    ) {
        TripResponse trip = tripService.create(request);

        return ResponseEntity
                .created(URI.create("/trips/" + trip.getId()))
                .body(
                        ApiResponse.<TripResponse>builder()
                                .success(true)
                                .data(trip)
                                .build()
                );
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<TripResponse>>> findAll(
            @RequestParam(required = false) Long routeId,
            @RequestParam(required = false) TripStatus status,
            @RequestParam(required = false) SaleStatus saleStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate departureDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fromDepartureAt,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime toDepartureAt,
            @RequestParam(required = false) @PositiveOrZero Integer page,
            @RequestParam(required = false) @Positive Integer size
    ) {
        HttpHeaders headers = new HttpHeaders();
        List<TripResponse> tripResponses;

        if (page != null && size != null) {
            var paged = tripService.findAllPaged(
                    routeId, status, saleStatus, departureDate, fromDepartureAt, toDepartureAt, page, size
            );
            headers.add("X-Total-Count", String.valueOf(paged.getTotalElements()));
            headers.add("X-Total-Pages", String.valueOf(paged.getTotalPages()));
            headers.add("X-Page-Number", String.valueOf(paged.getNumber()));
            headers.add("X-Page-Size", String.valueOf(paged.getSize()));
            tripResponses = paged.getContent();
        } else {
            tripResponses = tripService.findAll(
                    routeId, status, saleStatus, departureDate, fromDepartureAt, toDepartureAt
            );
        }

        return ResponseEntity.ok()
                .headers(headers)
                .body(ApiResponse.<List<TripResponse>>builder()
                        .success(true)
                        .data(tripResponses)
                        .build());
    }

    @GetMapping("/{id}")
    public ApiResponse<TripResponse> findById(@PathVariable Long id) {
        return toTripApiResponse(tripService.findById(id));
    }

    @GetMapping("/management/page")
    public ApiResponse<ManagementPage> managementPage(
            @RequestParam(defaultValue = "0") @PositiveOrZero int page,
            @RequestParam(defaultValue = "10") @Positive int size,
            @RequestParam(required = false) Long routeId,
            @RequestParam(required = false) TripStatus status,
            @RequestParam(required = false) SaleStatus saleStatus,
            @RequestParam(required = false) LocalDate departureDate,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "departureAt") String sort,
            @RequestParam(defaultValue = "false") boolean descending
    ) {
        var result = tripService.managementPage(routeId, status, saleStatus, departureDate, q, page, size, sort, descending);
        loadManagementDetails(result.getContent());
        return ApiResponse.<ManagementPage>builder().success(true)
                .data(new ManagementPage(result.getContent(), result.getTotalElements())).build();
    }

    public record ManagementPage(
            List<TripResponse> rows,
            long total
    ) {
    }

    @GetMapping("/management")
    public ApiResponse<List<TripResponse>> findAllForAdmin() {
        List<TripResponse> trips = tripService.findAll();
        loadManagementDetails(trips);

        return ApiResponse.<List<TripResponse>>builder()
                .success(true)
                .data(trips)
                .build();
    }

    @GetMapping("/management/{id}")
    public ApiResponse<TripResponse> findByIdForAdmin(@PathVariable Long id) {
        TripResponse trip = tripService.findById(id);
        loadManagementDetails(List.of(trip));
        return toTripApiResponse(trip);
    }

    private void loadManagementDetails(List<TripResponse> trips) {
        var assigned = tripDriverService.assignedTripIds(trips.stream().map(TripResponse::getId).toList());
        trips.forEach(trip -> trip.setHasAssignments(assigned.contains(trip.getId())));
        try {
            Map<String, Integer> counts = bookingCountsClient.bookedSeats(
                    trips.stream().map(TripResponse::getCode).toList()
            );
            trips.forEach(trip -> trip.setBookedSeats(counts.get(trip.getCode())));
        } catch (BusinessException exception) {
            if (exception.getErrorCode() != TripErrorCode.TRANSPORT_BOOKED_SEATS_UNAVAILABLE) {
                throw exception;
            }
            // Keep the trip list usable when Booking is unavailable. Missing counts block deletion.
        }
    }

    @PutMapping("/{id}")
    public ApiResponse<TripResponse> updateDraft(
            @PathVariable Long id,
            @Valid @RequestBody TripUpdateRequest request
    ) {
        return toTripApiResponse(tripService.updateDraft(id, request));
    }

    @PostMapping("/{id}/publish")
    public ApiResponse<TripResponse> publish(@PathVariable Long id) {
        return toTripApiResponse(tripService.publish(id));
    }

    @PutMapping("/{id}/vehicle")
    public ApiResponse<TripResponse> assignVehicle(
            @PathVariable Long id,
            @Valid @RequestBody TripOperations.Vehicle request
    ) {
        return toTripApiResponse(tripService.assignVehicle(id, request.vehicleId()));
    }

    @PutMapping("/{id}/primary-driver")
    public ApiResponse<TripDriverResponse> replacePrimary(
            @PathVariable Long id,
            @Valid @RequestBody TripOperations.PrimaryDriver request
    ) {
        TripDriverResponse tripDriverResponse = tripDriverService.replacePrimary(id, request.driverId());

        return toTripDriverApiResponse(tripDriverResponse);
    }

    @PutMapping("/{id}/sale-status")
    public ApiResponse<TripResponse> changeSaleStatus(
            @PathVariable Long id,
            @Valid @RequestBody TripOperations.Sale request
    ) {
        return toTripApiResponse(tripService.changeSaleStatus(id, request.saleStatus()));
    }

    @PutMapping("/{id}/estimate")
    public ApiResponse<TripResponse> changeEstimate(
            @PathVariable Long id,
            @RequestBody TripOperations.Estimate request
    ) {
        return toTripApiResponse(tripService.changeEstimate(
                id,
                request.estimatedDepartureAt(),
                request.estimatedArrivalAt()
        ));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<TripResponse> cancel(
            @PathVariable Long id,
            @Valid @RequestBody TripOperations.Cancellation request
    ) {
        return toTripApiResponse(tripService.cancel(id, request.reason()));
    }

    private ApiResponse<TripResponse> toTripApiResponse(TripResponse trip) {
        return ApiResponse.<TripResponse>builder()
                .success(true)
                .data(trip)
                .build();
    }

    private ApiResponse<TripDriverResponse> toTripDriverApiResponse(TripDriverResponse tripDriver) {
        return ApiResponse.<TripDriverResponse>builder()
                .success(true)
                .data(tripDriver)
                .build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        tripService.delete(id);

        return ResponseEntity.noContent().build();
    }
}
