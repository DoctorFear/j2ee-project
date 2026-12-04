import { useWatch } from "react-hook-form";
import type { CreateFormExtensionProps } from "../shared/types/module-config";
import { ResourceSchedule } from "./ResourceSchedule";
export function StatusImpact({ control, entity }: CreateFormExtensionProps) {
  const status = useWatch({ control, name: "status" });
  if (
    !entity ||
    !("id" in entity) ||
    !("status" in entity) ||
    !status ||
    status === "ACTIVE" ||
    entity.status === status
  )
    return null;
  const resource = "licensePlate" in entity ? "vehicles" : "fullName" in entity ? "drivers" : "stations";
  return <ResourceSchedule resource={resource} id={entity.id} upcoming />;
}
