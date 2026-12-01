package com.futabus.transport.statistics.repository;

import com.futabus.transport.statistics.entity.TripStatistic;
import org.springframework.data.jpa.repository.JpaRepository;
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
            where (:routeId is null or route.id = :routeId)
              and (:fromDeparture is null or trip.departureAt >= :fromDeparture)
              and (:beforeDeparture is null or trip.departureAt < :beforeDeparture)
            """)
    List<TripStatistic> findForReport(Long routeId, LocalDateTime fromDeparture, LocalDateTime beforeDeparture);
}
