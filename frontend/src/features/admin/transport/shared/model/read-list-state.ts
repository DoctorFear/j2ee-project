import type { ModuleConfig } from "../types/module-config";
import type { EntityListState } from "../types/entity-list-state";

export function readEntityListState(
  config: Pick<ModuleConfig, "columns" | "defaultSort" | "filterByRoute" | "filterByDepartureDate">,
  params: URLSearchParams
): EntityListState {
  const requestedSort = params.get("sort");
  const page = Number(params.get("page"));
  return {
    q: params.get("q") ?? "",
    status: params.get("status") ?? "",
    sortKey:
      requestedSort && (requestedSort === "id" || config.columns.includes(requestedSort))
        ? requestedSort
        : (config.defaultSort ?? config.columns[0]),
    desc: params.get("direction") === "desc",
    page: Number.isSafeInteger(page) && page > 0 ? page : 1,
    pageSize: [10, 25, 50].includes(Number(params.get("size"))) ? Number(params.get("size")) : 10,
    routeId: config.filterByRoute ? Number(params.get("routeId")) || undefined : undefined,
    fromDate: config.filterByDepartureDate ? params.get("fromDate") || undefined : undefined,
    toDate: config.filterByDepartureDate ? params.get("toDate") || undefined : undefined,
  };
}
