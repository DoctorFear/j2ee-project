import { formatLocalDate } from "../../shared/format/format-value";
import { entityLabelWithId } from "../../shared/model/entity-label";
import { useState } from "react";
import { AdminField } from "@/components/shared/AdminField";
import { NativeSelect } from "@/components/ui/native-select";
import { Link } from "react-router-dom";
import { apiClient } from "@/api/client";
import { Button } from "@/components/ui/button";
import { useEntityList } from "../../shared/hooks/useEntityList";
import { useSchedules, overlaps } from "../../shared/hooks/useSchedules";
import { useTransportAction } from "../../shared/hooks/useTransportAction";
import { ActionResult } from "../../shared/components/ActionResult";
import { vehiclesApi } from "../../vehicles/api";
import { driversApi } from "../../drivers/api";
import { tripDriversApi } from "../../trip-drivers/api";
import { routeStopsApi } from "../../route-stops/api";
import { stationsApi } from "../../stations/api";
import { routesApi } from "../../routes/api";
import { itineraryIssues } from "../../route-stops/itinerary";
import type { Trip } from "../types";

export function DispatchPanel({ trip }: { trip: Trip }) {
  const vehicles = useEntityList(vehiclesApi),
    drivers = useEntityList(driversApi),
    crew = useEntityList(tripDriversApi),
    trips = useSchedules();
  const stops = useEntityList(routeStopsApi, { routeId: trip.routeId }),
    stations = useEntityList(stationsApi),
    routes = useEntityList(routesApi);
  const [vehicle, setVehicle] = useState(""),
    [driver, setDriver] = useState(""),
    [role, setRole] = useState("PRIMARY");
  const assigned = crew.data?.filter((a) => a.tripId === trip.id) ?? [];
  const editable = ["DRAFT", "SCHEDULED"].includes(trip.status);
  const vehicleEditable = trip.status === "DRAFT" || (trip.status === "SCHEDULED" && trip.saleStatus === "NOT_OPEN");
  const save = useTransportAction((kind: "vehicle" | "crew") =>
    kind === "vehicle"
      ? apiClient("/trips/" + trip.id + "/vehicle", { method: "PUT", data: { vehicleId: Number(vehicle) } })
      : role === "PRIMARY"
        ? apiClient("/trips/" + trip.id + "/primary-driver", { method: "PUT", data: { driverId: Number(driver) } })
        : apiClient("/trip-drivers", { method: "POST", data: { tripId: trip.id, driverId: Number(driver), role } })
  );
  const busy = (trips.data ?? []).filter((t) => overlaps(trip, t));
  const conflict = (t: Trip | undefined) =>
    t
      ? " · Bận " +
        t.code +
        " (" +
        formatLocalDate(t.actualDepartureAt ?? t.estimatedDepartureAt ?? t.departureAt) +
        " – " +
        formatLocalDate(t.estimatedArrivalAt ?? t.arrivalAt) +
        ")"
      : "";
  const vehicleOptions =
    vehicles.data
      ?.filter((v) => v.status === "ACTIVE")
      .map((v) => ({
        id: v.id,
        label: entityLabelWithId(v),
        reason: conflict(busy.find((t) => t.vehicleId === v.id)),
      })) ?? [];
  const driverOptions =
    drivers.data
      ?.filter((d) => d.status === "ACTIVE")
      .map((d) => ({
        id: d.id,
        label: entityLabelWithId(d),
        reason:
          d.licenseExpiryOn && d.licenseExpiryOn < (trip.estimatedDepartureAt ?? trip.departureAt).slice(0, 10)
            ? " · GPLX hết hạn " + d.licenseExpiryOn
            : conflict(busy.find((t) => crew.data?.some((a) => a.tripId === t.id && a.driverId === d.id))),
      })) ?? [];
  const calls = [vehicles, drivers, crew, trips, stops, stations, routes];
  const problem = calls.find((q) => q.isError);
  if (problem) return <p role="alert">{problem.error?.message}</p>;
  if (calls.some((q) => q.isPending)) return <p>Đang tải lịch điều phối…</p>;
  const route = routes.data?.find((r) => r.id === trip.routeId);
  const issues = itineraryIssues(stops.data ?? [], stations.data ?? []);
  if (
    !route ||
    route.status !== "ACTIVE" ||
    trip.departureAt < route.effectiveFromAt ||
    (route.effectiveToAt && trip.departureAt >= route.effectiveToAt)
  )
    issues.push("Tuyến chưa hiệu lực tại giờ khởi hành.");
  const chosenVehicle = vehicleOptions.find((v) => v.id === trip.vehicleId);
  if (!chosenVehicle) issues.push("Chưa phân xe đang hoạt động.");
  else if (chosenVehicle.reason) issues.push(chosenVehicle.label + chosenVehicle.reason);
  if (!assigned.some((a) => a.role === "PRIMARY")) issues.push("Chưa phân tài xế chính.");
  for (const a of assigned) {
    const d = driverOptions.find((item) => item.id === a.driverId);
    if (!d || d.reason) issues.push(d ? d.label + d.reason : "Tài xế đã ngừng hoạt động.");
  }
  return (
    <section className="admin-panel space-y-3 p-4">
      <h2>Điều phối chuyến {trip.code}</h2>
      {trip.status === "DRAFT" && (
        <>
          <h3>Điều kiện công bố</h3>
          {issues.length ? (
            <ul>
              {issues.map((x, i) => (
                <li key={i}>{x}</li>
              ))}
            </ul>
          ) : (
            <p>Đủ điều kiện theo lịch hiện tại.</p>
          )}
          <Link className="text-primary" to={"/admin/routes/" + trip.routeId}>
            Xem lộ trình
          </Link>
        </>
      )}
      {vehicleEditable && (
        <div className="admin-field-row">
          <AdminField id="dispatch-vehicle" label="Phương tiện" width="wide">
            <NativeSelect id="dispatch-vehicle" value={vehicle} onChange={(e) => setVehicle(e.target.value)}>
              <option value="">Chọn xe</option>
              {vehicleOptions.map((v) => (
                <option key={v.id} value={v.id} disabled={!!v.reason}>
                  {v.label}
                  {v.reason}
                </option>
              ))}
            </NativeSelect>
          </AdminField>
          <Button disabled={!vehicle || save.isPending} onClick={() => save.mutate("vehicle")}>
            Phân hoặc đổi xe
          </Button>
        </div>
      )}
      {editable && (
        <div className="admin-field-row">
          <AdminField id="dispatch-role" label="Vai trò">
            <NativeSelect id="dispatch-role" value={role} onChange={(e) => setRole(e.target.value)}>
              <option value="PRIMARY">Tài xế chính</option>
              <option value="RELIEF">Tài xế phụ</option>
            </NativeSelect>
          </AdminField>
          <AdminField id="dispatch-driver" label="Tài xế" width="wide">
            <NativeSelect id="dispatch-driver" value={driver} onChange={(e) => setDriver(e.target.value)}>
              <option value="">Chọn tài xế</option>
              {driverOptions.map((d) => (
                <option key={d.id} value={d.id} disabled={!!d.reason}>
                  {d.label}
                  {d.reason}
                </option>
              ))}
            </NativeSelect>
          </AdminField>
          <Button disabled={!driver || save.isPending} onClick={() => save.mutate("crew")}>
            {role === "PRIMARY" ? "Phân hoặc thay tài xế chính" : "Thêm tài xế phụ"}
          </Button>
        </div>
      )}
      {trip.status === "DRAFT" && assigned.length > 0 && (
        <p>
          Để xóa bản nháp, cần{" "}
          <Link className="text-primary" to={"/admin/trip-drivers?tripId=" + trip.id}>
            gỡ các phân công
          </Link>
          .
        </p>
      )}
      <ActionResult action={save} />
    </section>
  );
}
