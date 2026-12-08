import { ArrowRight } from "lucide-react";
import { EntityListPage } from "../../shared/pages/EntityListPage";
import { useEntityList } from "../../shared/hooks/useEntityList";
import { routeStopsApi } from "../../route-stops/api";
import type { RouteStop } from "../../route-stops/types";
import { stationsApi } from "../../stations/api";
import { routesModule } from "../module";
import type { TransportRoute } from "../types";

export default function RoutesPage() {
  const stops = useEntityList(routeStopsApi);
  const stations = useEntityList(stationsApi);
  const stationNames = new Map(stations.data?.map((station) => [station.id, station.name]));
  const ends = new Map<number, { first: RouteStop; last: RouteStop }>();
  for (const stop of stops.data ?? []) {
    const route = ends.get(stop.routeId);
    if (!route) {
      ends.set(stop.routeId, { first: stop, last: stop });
      continue;
    }
    if (stop.stopOrder < route.first.stopOrder) route.first = stop;
    if (stop.stopOrder > route.last.stopOrder) route.last = stop;
  }

  return (
    <EntityListPage
      config={routesModule}
      renderCell={(row, field) => {
        if (field !== "name") return undefined;
        const route = row as TransportRoute;
        const end = ends.get(route.id);
        const from = end && stationNames.get(end.first.stationId);
        const to = end && stationNames.get(end.last.stationId);
        return (
          <>
            {route.name}
            {from && to && end.first.id !== end.last.id && (
              <small className="admin-record-meta mt-1 inline-flex flex-wrap items-center gap-x-1.5">
                {from} <ArrowRight aria-label="đến" size={12} /> {to}
              </small>
            )}
          </>
        );
      }}
    />
  );
}
