import { apiClient } from "@/api/client";
import type { EntityApi, EntityListOptions } from "../types/entity-api";
import type { EntityMap, Resource } from "../types/resource";
export function createResourceApi<K extends Resource>(
  resource: K,
  listParams?: (options: EntityListOptions) => Record<string, string | number | undefined> | undefined
): EntityApi<K> {
  const endpoint = "/" + resource;
  return {
    resource,
    list: (options = {}) =>
      apiClient<EntityMap[K][]>(endpoint, {
        params: listParams?.(options),
        signal: options.signal,
      }),
    detail: (id, signal) => apiClient<EntityMap[K]>(endpoint + "/" + id, { signal }),
    create: (values) => apiClient<EntityMap[K]>(endpoint, { method: "POST", data: values }),
    update: (id, values) => apiClient<EntityMap[K]>(endpoint + "/" + id, { method: "PUT", data: values }),
    remove: (id) => apiClient<void>(endpoint + "/" + id, { method: "DELETE" }),
  };
}
