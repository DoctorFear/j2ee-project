package com.futabus.transport.statistics.service;

import com.futabus.transport.common.exception.BusinessException;
import com.futabus.transport.statistics.dto.BookingTripSales;
import com.futabus.transport.trip.client.BookingCountsClient;
import com.futabus.transport.trip.entity.Trip;
import com.futabus.transport.trip.repository.TripRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix = "transport.booking", name = "statistics-sync-enabled", matchIfMissing = true)
public class TripStatisticSync {
    private static final int BATCH_SIZE = 10;

    private final TripRepository tripRepository;
    private final BookingCountsClient bookingClient;
    private final TripStatisticService statisticService;
    private final Clock transportClock;

    @Scheduled(
            initialDelayString = "${transport.booking.statistics-sync-delay}",
            fixedDelayString = "${transport.booking.statistics-sync-delay}"
    )
    public void synchronize() {
        long afterId = 0;
        List<Trip> trips;
        do {
            trips = tripRepository.findByPublishedAtIsNotNullAndIdGreaterThanOrderByIdAsc(
                    afterId, PageRequest.of(0, BATCH_SIZE));
            if (trips.isEmpty()) {
                return;
            }

            LocalDateTime observedAt = LocalDateTime.now(transportClock);
            Map<String, BookingTripSales> salesByCode;
            try {
                salesByCode = bookingClient.tripSales(trips.stream().map(Trip::getCode).toList());
            } catch (BusinessException exception) {
                log.warn("Trip statistics sync paused ({})", exception.getErrorCode().name());
                return;
            }

            for (Trip trip : trips) {
                try {
                    statisticService.synchronizeFromBooking(trip.getId(), salesByCode.get(trip.getCode()), observedAt);
                } catch (BusinessException exception) {
                    log.warn("Trip statistics sync skipped for trip {} ({})", trip.getId(), exception.getErrorCode().name());
                }
            }
            afterId = trips.getLast().getId();
        } while (trips.size() == BATCH_SIZE);
    }
}
