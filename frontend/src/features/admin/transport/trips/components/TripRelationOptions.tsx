import { useWatch, type Control } from "react-hook-form";
import { NativeSelectOption } from "@/components/ui/native-select";
import { EntityOptions } from "../../shared/components/EntityOptions";
import { useEntityList } from "../../shared/hooks/useEntityList";
import { getVehicleAvailability } from "../../shared/model/availability";
import { entityId } from "../../shared/model/entity-id";
import { entityLabelWithId } from "../../shared/model/entity-label";
import type { EntityApi } from "../../shared/types/entity-api";
import type { FormValues } from "../../shared/types/form";
import type { TransportEntity } from "../../shared/types/resource";
import { vehiclesApi } from "../../vehicles/api";
import { tripsApi } from "../api";

export function TripRelationOptions({
  api,
  control,
  entity,
}: {
  api: EntityApi;
  control: Control<FormValues>;
  entity?: TransportEntity;
}) {
  const forVehicles = api.resource === "vehicles";
  const vehicles = useEntityList(vehiclesApi, { enabled: forVehicles });
  const trips = useEntityList(tripsApi, { enabled: forVehicles });
  const [departureAt, arrivalAt] = useWatch({ control, name: ["departureAt", "arrivalAt"] });

  if (!forVehicles) return <EntityOptions api={api} />;
  if (vehicles.isPending || trips.isPending) return <option disabled>Đang tải…</option>;
  if (vehicles.isError || trips.isError) return <option disabled>Không thể tải lịch phương tiện</option>;
  if (!vehicles.data?.length) return <option disabled>Chưa có dữ liệu liên quan</option>;

  const currentId = entity ? Number(entityId(entity)) : undefined;
  const options = vehicles.data
    .map((vehicle) => ({
      vehicle,
      ...getVehicleAvailability(
        vehicle,
        typeof departureAt === "string" ? departureAt : undefined,
        typeof arrivalAt === "string" ? arrivalAt : undefined,
        trips.data ?? [],
        currentId
      ),
    }))
    .sort((a, b) => a.priority - b.priority);

  return options.map(({ vehicle, label }) => (
    <NativeSelectOption key={vehicle.id} value={vehicle.id}>
      {entityLabelWithId(vehicle)} — {label}
    </NativeSelectOption>
  ));
}
