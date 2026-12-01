package com.futabus.transport.trip.client;

import com.futabus.transport.common.exception.BusinessException;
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

    private record CountsResponse(
            boolean success,
            Map<String, Integer> data
    ) {
    }
}
