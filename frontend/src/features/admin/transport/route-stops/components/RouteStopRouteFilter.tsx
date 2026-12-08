import { useId } from "react";
import { AdminField } from "@/components/shared/AdminField";
import { NativeSelect } from "@/components/ui/native-select";
import { entityLabelWithId } from "../../shared/model/entity-label";
import type { TransportRoute } from "../../routes/types";

export function RouteStopRouteFilter({
  routes,
  routeId,
  onChange,
}: {
  routes: TransportRoute[];
  routeId: string;
  onChange: (routeId: string) => void;
}) {
  const id = useId();
  return (
    <AdminField id={id} label="Tuyến vận tải" width="wide">
      <NativeSelect
        id={id}
        aria-label="Lọc tuyến vận tải"
        value={routeId}
        onChange={(event) => onChange(event.target.value)}
      >
        <option value="">Tất cả tuyến</option>
        {routes.map((route) => (
          <option key={route.id} value={route.id}>
            {entityLabelWithId(route)}
          </option>
        ))}
      </NativeSelect>
    </AdminField>
  );
}
