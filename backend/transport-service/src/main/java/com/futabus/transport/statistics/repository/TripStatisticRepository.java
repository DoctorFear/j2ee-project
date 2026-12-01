package com.futabus.transport.statistics.repository;

import com.futabus.transport.statistics.entity.TripStatistic;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface TripStatisticRepository extends JpaRepository<TripStatistic, Long> {
    @Query("""
            select statistic
            from TripStatistic statistic
            join fetch statistic.trip trip
            join fetch trip.route route
            where (:tripId is null or trip.id = :tripId)
              and trip.publishedAt is not null
              and trip.capacitySnapshot > 0
              and statistic.validTicketCount <= trip.capacitySnapshot
              and statistic.refundedAmount <= statistic.collectedAmount
              and (:routeId is null or route.id = :routeId)
              and (:fromDeparture is null or trip.departureAt >= :fromDeparture)
              and (:beforeDeparture is null or trip.departureAt < :beforeDeparture)
            """)
    List<TripStatistic> findForReport(Long tripId, Long routeId, LocalDateTime fromDeparture, LocalDateTime beforeDeparture);

    @Modifying
    @Query("update TripStatistic s set s.bookingObservedAt = :observedAt where s.tripId = :tripId")
    void recordBookingObservation(Long tripId, LocalDateTime observedAt);

    @Modifying
    @Query("delete from TripStatistic s where s.tripId = :tripId")
    void deleteForTrip(Long tripId);
}
