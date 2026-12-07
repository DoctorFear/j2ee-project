package com.futabus.transport.trip.repository;

import org.springframework.data.jpa.repository.Query;
import java.util.Set;
import com.futabus.transport.trip.entity.TripDriver;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import com.futabus.transport.trip.enums.RoleDriver;

@Repository
public interface TripDriverRepository extends JpaRepository<TripDriver, Long> {
    boolean existsByTripIdAndDriverId(Long tripId, Long driverId);

    @Query("select distinct a.trip.id from TripDriver a where a.trip.id in :ids")
    Set<Long> findAssignedTripIds(List<Long> ids);

    boolean existsByTripId(Long tripId);

    boolean existsByDriverId(Long driverId);

    boolean existsByTripIdAndRole(Long tripId, RoleDriver role);

    List<TripDriver> findByTripIdOrderByDriverIdAsc(Long tripId);

    @EntityGraph(attributePaths = "driver")
    List<TripDriver> findByTripIdIn(List<Long> tripIds);

    List<TripDriver> findByDriverId(Long driverId);
}
