import type { TransportEntity } from "../types/resource";
import { entityId } from "./entity-id";

export function entityLabel(entity: TransportEntity): string {
  if ("name" in entity)
    return "code" in entity ? `${entity.code} · ${entity.name} (v${entity.versionNo})` : entity.name;
  if ("licensePlate" in entity) return entity.licensePlate;
  if ("fullName" in entity) return entity.fullName;
  if ("code" in entity) return entity.code;
  return `#${entityId(entity)}`;
}

export function entityLabelWithId(entity: TransportEntity): string {
  const id = `#${entityId(entity)}`;
  const label = entityLabel(entity);
  return label === id ? id : `${id} · ${label}`;
}
