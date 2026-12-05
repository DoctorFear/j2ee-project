import { useMemo } from "react";
import { useWatch, type Control, type FieldValues } from "react-hook-form";
import { NativeSelectOption } from "@/components/ui/native-select";
import { useEntityList } from "@/features/admin/transport/shared/hooks/useEntityList";
import { entityLabel } from "@/features/admin/transport/shared/model/entity-label";
import { entityId } from "@/features/admin/transport/shared/model/entity-id";
import { getDriverAvailability, getVehicleAvailability } from "@/features/admin/transport/shared/model/availability";
import { tripsApi } from "../../trips/api";
import { tripDriversApi } from "../../trip-drivers/api";
import type { Driver } from "../../drivers/types";
import type { Vehicle } from "../../vehicles/types";
import type { EntityApi } from "../types/entity-api";
import type { ModuleConfig } from "../types/module-config";
import type { TransportEntity } from "../types/resource";

function renderOptionList(
  isPending: boolean,
  isError: boolean,
  rows: { entity: TransportEntity; suffix: string }[],
) {
  if (isPending) return <option disabled>Đang tải…</option>;
  if (isError) return <option disabled>Không thể tải danh sách</option>;
  if (rows.length === 0) return <option disabled>Chưa có dữ liệu liên quan</option>;
  return rows.map(({ entity, suffix }) => (
    <NativeSelectOption key={entityId(entity)} value={entityId(entity)}>
      {entityLabel(entity)}
      {suffix}
    </NativeSelectOption>
  ));
}

function AvailabilityOptions({
  api,
  mode,
  formControl,
  currentEntityId,
}: {
  api: EntityApi;
  mode: "vehicle" | "driver";
  formControl: Control<FieldValues>;
  currentEntityId?: number;
}) {
  const query = useEntityList(api);
  const tripsQuery = useEntityList(tripsApi);
  const assignmentsQuery = useEntityList(tripDriversApi, { enabled: mode === "driver" });

  const watchNames: string[] = mode === "vehicle" ? ["departureAt", "arrivalAt"] : ["tripId"];
  const watched = useWatch({
    control: formControl,
    name: watchNames,
  });

  const rows = useMemo(() => {
    const items = query.data ?? [];
    const trips = tripsQuery.data ?? [];

    if (mode === "vehicle") {
      const [departureAt, arrivalAt] = watched as [string | undefined, string | undefined];
      return items
        .map((entity) => {
          const info = getVehicleAvailability(entity as Vehicle, departureAt, arrivalAt, trips, currentEntityId);
          return { entity, suffix: ` — ${info.label}`, priority: info.priority };
        })
        .sort((a, b) => a.priority - b.priority);
    }

    const [rawTripId] = watched as [number | string | undefined];
    const targetTripId = typeof rawTripId === "number" ? rawTripId : Number(rawTripId) || undefined;
    const assignments = assignmentsQuery.data ?? [];

    return items
      .map((entity) => {
        const info = getDriverAvailability(entity as Driver, targetTripId, trips, assignments, currentEntityId);
        return { entity, suffix: ` — ${info.label}`, priority: info.priority };
      })
      .sort((a, b) => a.priority - b.priority);
  }, [query.data, mode, tripsQuery.data, assignmentsQuery.data, watched, currentEntityId]);

  return <>{renderOptionList(query.isPending, query.isError, rows)}</>;
}

export function EntityOptions({
  api,
  config,
  formControl,
  currentEntityId,
}: {
  api: EntityApi;
  config?: ModuleConfig;
  formControl?: Control<FieldValues>;
  currentEntityId?: number;
}) {
  const mode =
    formControl && config?.resource === "trips" && api.resource === "vehicles"
      ? "vehicle"
      : formControl && config?.resource === "trip-drivers" && api.resource === "drivers"
        ? "driver"
        : null;

  if (mode && formControl) {
    return (
      <AvailabilityOptions
        api={api}
        mode={mode}
        formControl={formControl}
        currentEntityId={currentEntityId}
      />
    );
  }

  return <PlainEntityOptions api={api} />;
}

function PlainEntityOptions({ api }: { api: EntityApi }) {
  const query = useEntityList(api);
  const rows = (query.data ?? []).map((entity) => ({ entity, suffix: "" }));
  return <>{renderOptionList(query.isPending, query.isError, rows)}</>;
}
