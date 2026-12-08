import { formatLocalDate } from "../shared/format/format-value";
import { entityLabelWithId } from "../shared/model/entity-label";
import { useWatch, type Control } from "react-hook-form";
import type { FormValues } from "../shared/types/form";
import type { EntityApi } from "../shared/types/entity-api";
import { overlaps } from "../shared/hooks/useSchedules";
import { useEntityList } from "../shared/hooks/useEntityList";
import { driversApi } from "../drivers/api";
import { tripDriversApi } from "./api";
import { tripsApi } from "../trips/api";
export function CrewOptions({ api, control }: { api: EntityApi; control: Control<FormValues> }) {
  const trips = useEntityList(tripsApi);
  const selected = useWatch({ control, name: "tripId" });
  const forDrivers = api.resource === "drivers";
  const drivers = useEntityList(driversApi, { enabled: forDrivers });
  const crew = useEntityList(tripDriversApi, { enabled: forDrivers });
  if (trips.error || drivers.error || crew.error) return <option disabled>Chưa tải được lịch phân công</option>;
  if (!forDrivers)
    return (
      <>
        {trips.data
          ?.filter((t) => ["DRAFT", "SCHEDULED"].includes(t.status))
          .map((t) => (
            <option key={t.id} value={t.id}>
              {entityLabelWithId(t)}
            </option>
          ))}
      </>
    );
  const trip = trips.data?.find((t) => t.id === Number(selected));
  if (!trip) return <option disabled>Chọn chuyến trước</option>;
  const busy = trips.data?.filter((t) => overlaps(trip, t)) ?? [];
  return (
    <>
      {drivers.data
        ?.filter((d) => d.status === "ACTIVE")
        .map((d) => {
          const conflict = busy.find((t) => crew.data?.some((a) => a.driverId === d.id && a.tripId === t.id));
          const expired =
            d.licenseExpiryOn && d.licenseExpiryOn < (trip.estimatedDepartureAt ?? trip.departureAt).slice(0, 10);
          const assigned = crew.data?.some((a) => a.tripId === trip.id && a.driverId === d.id);
          const reason = assigned
            ? "Đã phân công"
            : expired
              ? "GPLX hết hạn"
              : conflict
                ? "Bận chuyến " +
                  conflict.code +
                  " · " +
                  formatLocalDate(conflict.estimatedDepartureAt ?? conflict.departureAt)
                : "";
          return (
            <option key={d.id} disabled={!!reason} value={d.id}>
              {entityLabelWithId(d)}
              {reason && " · " + reason}
            </option>
          );
        })}
    </>
  );
}
