import { useEffect } from "react";
import { useWatch } from "react-hook-form";
import { useEntityList } from "../../shared/hooks/useEntityList";
import type { CreateFormExtensionProps } from "../../shared/types/module-config";
import { segmentsApi } from "../../segments/module";
import { stationsApi } from "../../stations/api";
import { routeStopsApi } from "../api";
export function StopSuggestions({ control, setValue, entity }: CreateFormExtensionProps) {
  const [route, order, station] = useWatch({ control, name: ["routeId", "stopOrder", "stationId"] });
  const stops = useEntityList(routeStopsApi, { routeId: Number(route), enabled: !!route });
  const stations = useEntityList(stationsApi),
    segments = useEntityList(segmentsApi);
  useEffect(() => {
    if (entity || !stops.data) return;
    const last = stops.data.at(-1);
    setValue("stopOrder", (last?.stopOrder ?? 0) + 1);
    setValue("allowPickup", true);
    setValue("allowDropOff", !!last);
  }, [entity, route, stops.data, setValue]);
  const editing = entity && "stopOrder" in entity ? entity : undefined;
  const previous = stops.data?.filter((s) => s.id !== editing?.id)[Number(order) - 2];
  const changed =
    !editing ||
    editing.routeId !== Number(route) ||
    editing.stationId !== Number(station) ||
    editing.stopOrder !== Number(order);
  const segment = segments.data?.find(
    (s) => s.fromStationId === previous?.stationId && s.toStationId === Number(station)
  );
  useEffect(() => {
    if (changed && Number(order) === 1) {
      setValue("distanceKm", 0);
      setValue("offsetMinutes", 0);
      setValue("allowPickup", true);
      setValue("allowDropOff", false);
    } else if (changed && previous && segment) {
      setValue("distanceKm", Math.round((previous.distanceKm + segment.distanceKm) * 100) / 100);
      setValue("offsetMinutes", previous.offsetMinutes + segment.durationMinutes);
    }
  }, [changed, order, previous, segment, setValue]);
  return previous ? (
    <p>
      Điểm trước: {stations.data?.find((s) => s.id === previous.stationId)?.name} · {previous.distanceKm} km ·{" "}
      {previous.offsetMinutes} phút. {segment ? "Có đoạn đường mẫu." : "Nhập mốc lũy kế của điểm mới."}
    </p>
  ) : null;
}
