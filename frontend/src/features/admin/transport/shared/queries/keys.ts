import type { Resource } from "../types/resource";
import type { EntityListOptions } from "../types/entity-api";

export const transportKeys = {
  all: ["transport"] as const,
  list: (resource: Resource, filters: Pick<EntityListOptions, "routeId" | "fromDate" | "toDate">) =>
    ["transport", resource, "list", filters] as const,
  detail: (resource: Resource, id: number) => ["transport", resource, "detail", id] as const,
};
