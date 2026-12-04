package com.futabus.transport.statistics.service;

import java.time.Clock;
import com.futabus.transport.common.exception.BusinessException;
import com.futabus.transport.statistics.dto.BookingTripSales;
import com.futabus.transport.statistics.dto.TripStatisticIngestResult;
import com.futabus.transport.statistics.dto.request.TripStatisticIngestRequest;
import com.futabus.transport.statistics.dto.request.ManualStatistic;
import com.futabus.transport.statistics.dto.response.TripStatisticResponse;
import com.futabus.transport.statistics.entity.TripStatistic;
import com.futabus.transport.statistics.exception.TripStatisticErrorCode;
import com.futabus.transport.statistics.mapper.TripStatisticMapper;
import com.futabus.transport.statistics.repository.TripStatisticRepository;
import com.futabus.transport.trip.entity.Trip;
import com.futabus.transport.trip.enums.TripStatus;
import com.futabus.transport.trip.exception.TripErrorCode;
import com.futabus.transport.trip.repository.TripRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TripStatisticService {
    TripStatisticRepository tripStatisticRepository;
    Clock transportClock;
    TripRepository tripRepository;
    TripStatisticMapper tripStatisticMapper;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TripStatisticResponse saveManual(Long id, ManualStatistic request) {
        Trip trip = tripRepository.findLockedById(id)
                .orElseThrow(() -> new BusinessException(TripErrorCode.TRANSPORT_TRIP_NOT_FOUND));
        requirePublishedTrip(trip);
        TripStatistic current = tripStatisticRepository.findById(id).orElse(null);
        if (current != null && current.getBookingObservedAt() != null) {
            throw new BusinessException(TripStatisticErrorCode.TRANSPORT_TRIP_STATISTIC_BOOKING_MANAGED);
        }
        BigInteger revision = current == null ? BigInteger.ZERO : current.getSourceRevision();
        if (!revision.equals(request.expectedRevision())) {
            throw new BusinessException(TripStatisticErrorCode.TRANSPORT_TRIP_STATISTIC_STALE);
        }
        TripStatisticIngestRequest ingest = new TripStatisticIngestRequest();
        ingest.setTripId(id);
        ingest.setValidTicketCount(request.validTicketCount());
        ingest.setCollectedAmount(request.collectedAmount());
        ingest.setRefundedAmount(request.refundedAmount());
        ingest.setSourceRevision(revision.add(BigInteger.ONE));
        ingest.setSourceAsOfAt(LocalDateTime.now(transportClock));
        return saveTotals(trip, current, ingest).statistic();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TripStatisticIngestResult ingest(TripStatisticIngestRequest request) {
        Trip trip = tripRepository.findLockedById(request.getTripId())
                .orElseThrow(() -> new BusinessException(TripErrorCode.TRANSPORT_TRIP_NOT_FOUND));
        requirePublishedTrip(trip);

        TripStatistic statistic = tripStatisticRepository.findById(trip.getId()).orElse(null);
        boolean created = statistic == null;
        if (!created && statistic.getBookingObservedAt() != null) {
            throw new BusinessException(TripStatisticErrorCode.TRANSPORT_TRIP_STATISTIC_BOOKING_MANAGED);
        }

        if (!created && request.getSourceRevision().compareTo(statistic.getSourceRevision()) <= 0) {
            validateTotals(trip, statistic.getValidTicketCount(), statistic.getCollectedAmount(),
                    statistic.getRefundedAmount());
            TripStatisticResponse response = tripStatisticMapper.toTripStatisticResponse(statistic);

            return TripStatisticIngestResult.builder()
                    .statistic(response)
                    .created(false)
                    .build();
        }
        return saveTotals(trip, statistic, request);
    }

    private TripStatisticIngestResult saveTotals(Trip trip, TripStatistic statistic, TripStatisticIngestRequest request) {
        validateTotals(trip, request.getValidTicketCount(), request.getCollectedAmount(), request.getRefundedAmount());
        boolean created = statistic == null;
        if (created) {
            statistic = tripStatisticMapper.toTripStatistic(request);
            statistic.setTrip(trip);
        } else {
            tripStatisticMapper.updateStatistic(request, statistic);
        }

        statistic = tripStatisticRepository.saveAndFlush(statistic);
        TripStatisticResponse response = tripStatisticMapper.toTripStatisticResponse(statistic);

        return TripStatisticIngestResult.builder()
                .statistic(response)
                .created(created)
                .build();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void synchronizeFromBooking(Long tripId, BookingTripSales sales, LocalDateTime observedAt) {
        Trip trip = tripRepository.findLockedById(tripId)
                .orElseThrow(() -> new BusinessException(TripErrorCode.TRANSPORT_TRIP_NOT_FOUND));
        requirePublishedTrip(trip);
        TripStatistic statistic = tripStatisticRepository.findById(tripId)
                .orElseGet(() -> TripStatistic.builder().trip(trip).build());
        LocalDateTime previousObservation = statistic.getBookingObservedAt();
        if (previousObservation != null && !observedAt.isAfter(previousObservation)) {
            return;
        }

        validateTotals(trip, sales.bookedCount(), sales.grossRevenue(), sales.refundedAmount());
        boolean totalsUnchanged = previousObservation != null
                && statistic.getValidTicketCount() == sales.bookedCount()
                && statistic.getCollectedAmount().compareTo(sales.grossRevenue()) == 0
                && statistic.getRefundedAmount().compareTo(sales.refundedAmount()) == 0;
        if (totalsUnchanged) {
            tripStatisticRepository.recordBookingObservation(tripId, observedAt);
            return;
        }

        statistic.setValidTicketCount(sales.bookedCount());
        statistic.setCollectedAmount(sales.grossRevenue());
        statistic.setRefundedAmount(sales.refundedAmount());
        statistic.setSourceRevision(previousObservation == null
                ? BigInteger.ONE
                : statistic.getSourceRevision().add(BigInteger.ONE));
        statistic.setSourceAsOfAt(observedAt);
        statistic.setBookingObservedAt(observedAt);
        tripStatisticRepository.save(statistic);
    }

    @Transactional(readOnly = true)
    public List<TripStatisticResponse> findAll(Long routeId, LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BusinessException(TripStatisticErrorCode.TRANSPORT_TRIP_STATISTIC_INVALID_DATE_RANGE);
        }

        LocalDateTime fromDeparture = fromDate == null ? null : fromDate.atStartOfDay();
        LocalDateTime beforeDeparture = toDate == null ? null : toDate.plusDays(1).atStartOfDay();

        return tripStatisticRepository.findForReport(null, routeId, fromDeparture, beforeDeparture)
                .stream()
                .map(tripStatisticMapper::toTripStatisticResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public TripStatisticResponse findById(Long tripId) {
        TripStatistic statistic = getTripStatistic(tripId);

        return tripStatisticMapper.toTripStatisticResponse(statistic);
    }

    private TripStatistic getTripStatistic(Long tripId) {
        return tripStatisticRepository.findForReport(tripId, null, null, null).stream().findFirst()
                .orElseThrow(() -> new BusinessException(TripStatisticErrorCode.TRANSPORT_TRIP_STATISTIC_NOT_FOUND));
    }

    private void requirePublishedTrip(Trip trip) {
        if (trip.getStatus() == TripStatus.DRAFT || trip.getPublishedAt() == null) {
            throw new BusinessException(TripStatisticErrorCode.TRANSPORT_TRIP_STATISTIC_UNPUBLISHED_TRIP);
        }
    }

    private void validateTotals(Trip trip, int validTicketCount, BigDecimal collectedAmount, BigDecimal refundedAmount) {
        Integer capacity = trip.getCapacitySnapshot();
        if (capacity == null || capacity <= 0 || validTicketCount > capacity) {
            throw new BusinessException(TripStatisticErrorCode.TRANSPORT_TRIP_STATISTIC_CAPACITY_EXCEEDED);
        }
        if (refundedAmount.compareTo(collectedAmount) > 0) {
            throw new BusinessException(TripStatisticErrorCode.TRANSPORT_TRIP_STATISTIC_REFUND_EXCEEDS_COLLECTION);
        }
    }
}
