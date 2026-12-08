import { useState } from "react";
import { tripStatisticsApi } from "@/features/admin/transport/trip-statistics/api";
import { routesApi } from "@/features/admin/transport/routes/api";
import { driversApi } from "@/features/admin/transport/drivers/api";
import { vehiclesApi } from "@/features/admin/transport/vehicles/api";
import { tripsApi } from "@/features/admin/transport/trips/api";
import { useEntityList } from "@/features/admin/transport/shared/hooks/useEntityList";
import { aggregateStatistics } from "@/features/admin/dashboard/aggregate";
import { selectTripOverview } from "@/features/admin/dashboard/trip-overview";
import { useClock, vietnamLocalDateTime } from "@/lib/useClock";

export function useDashboard() {
  const now = useClock();
  const localNow = vietnamLocalDateTime(now);
  const [days, setDays] = useState(0);
  const toDate = days ? localNow.slice(0, 10) : undefined;
  const fromDate = days
    ? vietnamLocalDateTime(new Date(now.getTime() - (days - 1) * 86_400_000)).slice(0, 10)
    : undefined;
  const trips = useEntityList(tripsApi);
  const vehicles = useEntityList(vehiclesApi);
  const drivers = useEntityList(driversApi);
  const routes = useEntityList(routesApi);
  const statistics = useEntityList(tripStatisticsApi, { fromDate, toDate });
  const queries = [trips, vehicles, drivers, routes, statistics];
  const allTrips = trips.data ?? [];
  const tripsInRange =
    fromDate && toDate
      ? allTrips.filter((trip) => {
          const date = trip.departureAt.slice(0, 10);
          return date >= fromDate && date <= toDate;
        })
      : allTrips;
  const aggregate = aggregateStatistics(statistics.data ?? [], tripsInRange);
  const { statuses } = selectTripOverview(tripsInRange, localNow);
  const { futureTrips } = selectTripOverview(allTrips, localNow);
  const needsAttention = allTrips
    .filter((trip) => trip.status === "SCHEDULED" && trip.dispatchReady === false)
    .sort((a, b) => a.departureAt.localeCompare(b.departureAt));
  const lastSync = Math.min(...queries.filter((query) => query.isSuccess).map((query) => query.dataUpdatedAt));
  const refresh = () => Promise.all(queries.map((query) => query.refetch()));
  return {
    trips,
    vehicles,
    drivers,
    routes,
    statistics,
    queries,
    aggregate,
    statuses,
    futureTrips,
    needsAttention,
    tripsInRange,
    days,
    setDays,
    lastSync,
    refresh,
    fetching: queries.some((query) => query.isFetching),
  };
}
