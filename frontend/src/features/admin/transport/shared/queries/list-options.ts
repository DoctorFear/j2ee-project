import { queryOptions } from "@tanstack/react-query";
import type { EntityApi, EntityListOptions } from "../types/entity-api";
import type { Resource } from "../types/resource";
import { transportKeys } from "./keys";
export function entityListOptions<K extends Resource>(api: EntityApi<K>, options: EntityListOptions = {}) {
  const filters = { routeId: options.routeId, fromDate: options.fromDate, toDate: options.toDate };
  return queryOptions({
    queryKey: transportKeys.list(api.resource, filters),
    queryFn: ({ signal }) => api.list({ ...filters, signal }),
    staleTime: 60000,
  });
}
