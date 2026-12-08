import { formatLocalDate } from "../shared/format/format-value";
import { Link } from "react-router-dom";
import { useSchedules } from "../shared/hooks/useSchedules";
import { useEntityList } from "../shared/hooks/useEntityList";
import { tripDriversApi } from "../trip-drivers/api";
import { routeStopsApi } from "../route-stops/api";
import { routesApi } from "../routes/api";
import { vehiclesApi } from "../vehicles/api";
import { enumLabels } from "../shared/constants/enum-labels";

export function ResourceSchedule({
  resource,
  id,
  upcoming = false,
}: {
  resource: "stations" | "vehicles" | "drivers";
  id: number;
  upcoming?: boolean;
}) {
  const schedules = useSchedules();
  const assignments = useEntityList(tripDriversApi, { enabled: resource === "drivers" });
  const stops = useEntityList(routeStopsApi, { enabled: resource === "stations" });
  const routes = useEntityList(routesApi);
  const vehicles = useEntityList(vehiclesApi);
  const calls = [
    schedules,
    routes,
    vehicles,
    ...(resource === "stations" ? [stops] : resource === "drivers" ? [assignments] : []),
  ];
  const failed = calls.find((q) => q.isError);
  const crew = assignments.data?.filter((a) => a.driverId === id) ?? [];
  const routeIds = new Set(
    stops.data?.filter((s) => s.stationId === id && (s.allowPickup || s.allowDropOff)).map((s) => s.routeId)
  );
  const matches = (schedules.data ?? []).filter(
    (t) =>
      (!upcoming || ["SCHEDULED", "DRAFT", "RUNNING"].includes(t.status)) &&
      (resource === "vehicles"
        ? t.vehicleId === id
        : resource === "drivers"
          ? crew.some((a) => a.tripId === t.id)
          : routeIds.has(t.routeId))
  );
  return (
    <section className="admin-panel p-4">
      <h3>{upcoming ? "Chuyến cần rà soát trước khi đổi trạng thái" : "Lịch phân công"}</h3>
      {failed ? (
        <p role="alert">{failed.error?.message}</p>
      ) : calls.some((q) => q.isPending) ? (
        <p>Đang tải lịch…</p>
      ) : (
        <>
          {resource === "stations" && (
            <p>
              Tuyến đón trả tại trạm:{" "}
              {routes.data
                ?.filter((r) => routeIds.has(r.id))
                .map((r) => r.name)
                .join(", ") || "Chưa có"}
            </p>
          )}
          {matches.length === 0 ? (
            <p>Chưa có chuyến liên quan.</p>
          ) : (
            <ul>
              {matches.map((t) => (
                <li key={t.id}>
                  <Link className="text-primary" to={"/admin/trips/" + t.id}>
                    {t.code}
                  </Link>{" "}
                  · {formatLocalDate(t.departureAt)} · {routes.data?.find((r) => r.id === t.routeId)?.name} ·{" "}
                  {vehicles.data?.find((v) => v.id === t.vehicleId)?.licensePlate ?? "Chưa phân xe"} ·{" "}
                  {enumLabels[t.status]}{" "}
                  {resource === "drivers" && enumLabels[crew.find((a) => a.tripId === t.id)?.role ?? ""]}
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </section>
  );
}
