import { useEffect, useRef } from "react";
import { useWatch } from "react-hook-form";
import { routeStopsApi } from "../../route-stops/api";
import { routesApi } from "../../routes/api";
import { useEntityList } from "../../shared/hooks/useEntityList";
import type { CreateFormExtensionProps } from "../../shared/types/module-config";

export function TripCreateSuggestions({ control, getValues, setValue, entity }: CreateFormExtensionProps) {
  const [selectedRoute, departureAt] = useWatch({ control, name: ["routeId", "departureAt"] });
  const routeId = typeof selectedRoute === "number" ? selectedRoute : undefined;
  const routes = useEntityList(routesApi);
  const route = routes.data?.find(({ id }) => id === routeId);
  const stops = useEntityList(routeStopsApi, { routeId, enabled: routeId !== undefined });
  const duration =
    stops.data && stops.data.length >= 2
      ? stops.data.reduce((last, stop) => (stop.stopOrder > last.stopOrder ? stop : last)).offsetMinutes
      : 0;
  const lastPrice = useRef<number | undefined>(undefined);
  const lastArrival = useRef<string | undefined>(undefined);

  useEffect(() => {
    if (entity && "routeId" in entity && entity.routeId === routeId) return;
    if (route) {
      setValue("ticketPrice", route.basePrice, { shouldValidate: true });
    } else if (lastPrice.current !== undefined && getValues("ticketPrice") === lastPrice.current) {
      setValue("ticketPrice", "", { shouldValidate: true });
    }
    lastPrice.current = route?.basePrice;
  }, [route, routeId, entity, getValues, setValue]);

  useEffect(() => {
    // Treat the local Vietnam time as UTC for arithmetic so the browser's time zone cannot shift it.
    const departure = typeof departureAt === "string" ? Date.parse(departureAt + "Z") : NaN;
    const arrival =
      duration > 0 && Number.isFinite(departure)
        ? new Date(departure + duration * 60_000).toISOString().slice(0, 19)
        : undefined;

    if (arrival !== undefined) {
      setValue("arrivalAt", arrival, { shouldValidate: true });
    } else if (lastArrival.current !== undefined && getValues("arrivalAt") === lastArrival.current) {
      setValue("arrivalAt", "", { shouldValidate: true });
    }
    lastArrival.current = arrival;
  }, [routeId, departureAt, duration, getValues, setValue]);

  if (!routeId) return null;
  if (stops.isPending) {
    return (
      <p role="status" className="text-sm text-muted-foreground">
        Đang tải thời gian của tuyến…
      </p>
    );
  }
  if (stops.isError) {
    return <p className="text-sm text-muted-foreground">Không tải được thời lượng của tuyến đã chọn.</p>;
  }
  if (duration <= 0) {
    return <p className="text-sm text-muted-foreground">Tuyến chưa có đủ mốc thời gian để tính giờ đến.</p>;
  }
  return null;
}
