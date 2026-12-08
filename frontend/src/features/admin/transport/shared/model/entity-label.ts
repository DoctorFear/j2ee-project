import type { TransportEntity } from "../types/resource";
import { entityId } from "./entity-id";

export function entityLabel(entity: TransportEntity): string {
  if ("name" in entity) return entity.name;
  if ("tripCode" in entity) return entity.tripCode;
  if ("licensePlate" in entity) return entity.licensePlate;
  if ("fullName" in entity) return entity.fullName;
  if ("code" in entity) return entity.code;
  return `#${entityId(entity)}`;
}

export function entityLabelWithId(entity: TransportEntity): string {
  const id = `#${entityId(entity)}`;
  const label = entityLabel(entity);
  if ("name" in entity && "code" in entity) return `${label} (${entity.code}, v${entity.versionNo}, ${id})`;
  return label === id ? id : `${label} (${id})`;
}
