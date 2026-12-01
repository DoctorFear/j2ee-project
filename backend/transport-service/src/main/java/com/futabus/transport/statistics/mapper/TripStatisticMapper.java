package com.futabus.transport.statistics.mapper;

import com.futabus.transport.statistics.dto.request.TripStatisticIngestRequest;
import com.futabus.transport.statistics.dto.response.TripStatisticResponse;
import com.futabus.transport.statistics.entity.TripStatistic;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface TripStatisticMapper {
    @Mapping(target = "tripId", ignore = true)
    @Mapping(target = "trip", ignore = true)
    @Mapping(target = "bookingObservedAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    TripStatistic toTripStatistic(TripStatisticIngestRequest request);

    @Mapping(target = "tripCode", source = "trip.code")
    @Mapping(target = "routeId", source = "trip.route.id")
    @Mapping(target = "routeName", source = "trip.route.name")
    @Mapping(target = "departureAt", source = "trip.departureAt")
    @Mapping(target = "capacitySnapshot", source = "trip.capacitySnapshot")
    TripStatisticResponse toTripStatisticResponse(TripStatistic tripStatistic);

    @Mapping(target = "tripId", ignore = true)
    @Mapping(target = "trip", ignore = true)
    @Mapping(target = "bookingObservedAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateStatistic(TripStatisticIngestRequest request, @MappingTarget TripStatistic statistic);
}
