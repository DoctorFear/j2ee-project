package com.futabus.transport.trip.client;

import com.futabus.transport.common.exception.BusinessException;
import com.futabus.transport.statistics.dto.BookingTripSales;
import com.futabus.transport.statistics.exception.TripStatisticErrorCode;
import com.futabus.transport.trip.exception.TripErrorCode;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@FieldDefaults(level = AccessLevel.PRIVATE)
public class BookingCountsClient {
    static final int MAX_BATCH_SIZE = 100;

    final RestClient client;

    public BookingCountsClient(
            @Value("${transport.booking.url}") String bookingUrl,
            @Value("${transport.booking.internal-key}") String internalKey
    ) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));

        client = RestClient.builder()
                .baseUrl(bookingUrl)
                .requestFactory(requestFactory)
                .defaultHeader("X-Internal-Key", internalKey)
                .build();
    }

    public Map<String, Integer> bookedSeats(List<String> tripCodes) {
        Map<String, Integer> counts = new HashMap<>();

        for (int start = 0; start < tripCodes.size(); start += MAX_BATCH_SIZE) {
            List<String> batch = tripCodes.subList(
                start,
                Math.min(start + MAX_BATCH_SIZE, tripCodes.size())
            );
            counts.putAll(fetchBatch(batch));
        }

        return counts;
    }

    public boolean hasReservations(String tripCode) {
        ReservationsResponse response;
        try {
            response = client.post()
                    .uri("/internal/bookings/has-reservations?tripCode={code}", tripCode)
                    .retrieve()
                    .body(ReservationsResponse.class);
        } catch (RestClientException exception) {
            log.warn("Booking reservation check failed ({})", exception.getClass().getSimpleName());
            throw new BusinessException(TripErrorCode.TRANSPORT_BOOKED_SEATS_UNAVAILABLE);
        }

        if (response == null || !response.success() || response.data() == null) {
            throw new BusinessException(TripErrorCode.TRANSPORT_BOOKED_SEATS_UNAVAILABLE);
        }
        return response.data();
    }

    public List<StopCount> stopCounts(String tripCode) {
        try {
            StopCountsResponse response = client.get()
                    .uri("/internal/trips/{code}/stop-counts", tripCode)
                    .retrieve()
                    .body(StopCountsResponse.class);
            if (response != null && response.success() && response.data() != null) {
                return response.data();
            }
        } catch (RestClientException exception) {
            log.warn("Booking stop count request failed ({})", exception.getClass().getSimpleName());
        }

        return List.of();
    }

    public Map<String, BookingTripSales> tripSales(List<String> tripCodes) {
        SalesResponse response;
        try {
            response = client.get()
                    .uri(builder -> {
                        builder.path("/internal/reports/trip-sales");
                        Map<String, String> values = new HashMap<>();
                        // Keep a single code containing a comma as one list item in Booking.
                        List<String> queryCodes = tripCodes.size() == 1 ? List.of(tripCodes.getFirst(), tripCodes.getFirst())
                                : tripCodes;
                        for (int i = 0; i < queryCodes.size(); i++) {
                            String variable = "code" + i;
                            builder.queryParam("tripCodes", "{" + variable + "}");
                            values.put(variable, queryCodes.get(i));
                        }
                        return builder.build(values);
                    })
                    .retrieve()
                    .body(SalesResponse.class);
        } catch (RestClientException exception) {
            log.warn("Booking trip sales request failed ({})", exception.getClass().getSimpleName());
            throw new BusinessException(TripStatisticErrorCode.TRANSPORT_TRIP_STATISTIC_BOOKING_UNAVAILABLE);
        }

        if (response == null || !response.success() || response.data() == null) {
            throw new BusinessException(TripStatisticErrorCode.TRANSPORT_TRIP_STATISTIC_BOOKING_UNAVAILABLE);
        }
        Map<String, BookingTripSales> salesByCode = new HashMap<>();
        for (BookingTripSales sales : response.data()) {
            if (sales == null || sales.tripCode() == null || sales.bookedCount() == null || sales.bookedCount() < 0
                    || !validAmount(sales.grossRevenue()) || !validAmount(sales.refundedAmount())
                    || salesByCode.putIfAbsent(sales.tripCode(), sales) != null) {
                throw new BusinessException(TripStatisticErrorCode.TRANSPORT_TRIP_STATISTIC_BOOKING_UNAVAILABLE);
            }
        }
        if (salesByCode.size() != tripCodes.size() || !salesByCode.keySet().containsAll(tripCodes)) {
            throw new BusinessException(TripStatisticErrorCode.TRANSPORT_TRIP_STATISTIC_BOOKING_UNAVAILABLE);
        }
        return salesByCode;
    }

    private boolean validAmount(BigDecimal amount) {
        return amount != null && amount.signum() >= 0 && amount.stripTrailingZeros().scale() <= 0
                && amount.compareTo(BigDecimal.valueOf(999_999_999_999_999L)) <= 0;
    }

    private Map<String, Integer> fetchBatch(List<String> tripCodes) {
        CountsResponse response;
        try {
            response = client.post()
                    .uri("/internal/bookings/booked-counts")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(tripCodes)
                    .retrieve()
                    .body(CountsResponse.class);
        } catch (RestClientException exception) {
            log.warn("Booking seat count request failed ({})", exception.getClass().getSimpleName());
            throw new BusinessException(TripErrorCode.TRANSPORT_BOOKED_SEATS_UNAVAILABLE);
        }

        boolean malformed = response == null || !response.success() || response.data() == null
                || tripCodes.stream().anyMatch(code -> {
                    Integer count = response.data().get(code);
                    return count == null || count < 0;
                });
        if (malformed) {
            log.warn("Booking returned an incomplete seat count response");
            throw new BusinessException(TripErrorCode.TRANSPORT_BOOKED_SEATS_UNAVAILABLE);
        }

        return response.data();
    }

    public record StopCount(
            Long stationId,
            Integer stopOrder,
            int pickupCount,
            int dropOffCount
    ) {
    }

    private record StopCountsResponse(
            boolean success,
            List<StopCount> data
    ) {
    }

    private record CountsResponse(
            boolean success,
            Map<String, Integer> data
    ) {
    }

    private record ReservationsResponse(
            boolean success,
            Boolean data
    ) {
    }

    private record SalesResponse(
            boolean success,
            List<BookingTripSales> data
    ) {
    }
}
