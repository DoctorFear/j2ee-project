package com.futabus.transport.trip.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.futabus.transport.trip.entity.Trip;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import com.futabus.transport.trip.enums.TripStatus;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface TripRepository extends JpaRepository<Trip, Long>, JpaSpecificationExecutor<Trip> {
    @Override
    @EntityGraph(attributePaths = "vehicle")
    List<Trip> findAll(Specification<Trip> spec, Sort sort);

    @Override
    @EntityGraph(attributePaths = "vehicle")
    Page<Trip> findAll(Specification<Trip> spec, Pageable pageable);

    Optional<Trip> findByCode(String code);

    boolean existsByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Trip e where e.id = :id")
    Optional<Trip> findLockedById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Trip t where t.code = :code")
    Optional<Trip> findLockedByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select t from Trip t
            where t.status in :statuses and t.departureAt <= :at
                  and (t.code like 'SEED-%' or t.code like 'FUTA-%' or t.code like 'DEMO-%')
            order by t.id
            """)
    List<Trip> findLockedSeedCandidates(Collection<TripStatus> statuses, LocalDateTime at);

    boolean existsByRouteId(Long routeId);

    boolean existsByVehicleId(Long vehicleId);

    boolean existsByVehicleIdAndStatusIn(Long vehicleId, Collection<TripStatus> statuses);

    boolean existsByRouteIdAndDepartureAtGreaterThanEqual(Long routeId, LocalDateTime departureAt);

    List<Trip> findByVehicleIdAndStatusIn(Long vehicleId, Collection<TripStatus> statuses);

    List<Trip> findByPublishedAtIsNotNullAndIdGreaterThanOrderByIdAsc(Long id, Pageable limit);

    @Query("""
            select a.trip
            from TripDriver a
            where a.driver.id = :driverId and a.trip.status in :statuses
            """)
    List<Trip> findByDriverAndStatuses(Long driverId, Collection<TripStatus> statuses);
}
