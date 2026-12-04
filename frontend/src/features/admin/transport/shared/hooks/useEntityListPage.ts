import { useSearchParams } from "react-router-dom";
import { useEffect, useState } from "react";
import type { Trip } from "../../trips/types";
import { apiClient } from "@/api/client";
import { vietnamLocalDateTime } from "@/lib/useClock";
import { useQueries, useQuery } from "@tanstack/react-query";
import { useEntityList } from "./useEntityList";
import { entityListOptions } from "../queries/list-options";
import { entityLabel } from "../model/entity-label";
import { entityId } from "../model/entity-id";
import { fieldRelation } from "../model/field-relation";
import { readEntityListState } from "../model/read-list-state";
import { selectEntityRows } from "../model/select-entity-rows";
import type { ModuleConfig } from "../types/module-config";
export function useEntityListPage(config: ModuleConfig) {
  const [params, setParams] = useSearchParams();
  const state = readEntityListState(config, params);
  const paged = config.resource === "trips";
  const all = useEntityList(config.api, { ...state, enabled: !paged });
  const filters = {
    page: Math.max(0, state.page - 1),
    size: state.pageSize,
    sort: state.sortKey,
    descending: state.desc,
    q: state.q,
    status: state.status || undefined,
    saleStatus: params.get("saleStatus") || undefined,
    routeId: params.get("routeId") || undefined,
    departureDate: params.get("departureDate") || undefined,
  };
  const server = useQuery({
    queryKey: ["transport", "trips", "management-page", filters],
    enabled: paged,
    queryFn: ({ signal }) =>
      apiClient<{ rows: Trip[]; total: number }>("/trips/management/page", { signal, params: filters }),
  });
  const query = paged ? server : all;
  const totalPages = Math.max(1, Math.ceil((server.data?.total ?? 0) / state.pageSize));
  useEffect(() => {
    if (paged && server.isSuccess && state.page > totalPages) {
      const next = new URLSearchParams(params);
      next.set("page", String(totalPages));
      setParams(next, { replace: true });
    }
  }, [paged, server.isSuccess, state.page, totalPages, params, setParams]);
  const sources = [
    ...new Set(
      config.columns.flatMap((field) => {
        const source = fieldRelation(config, field);
        return source ? [source] : [];
      })
    ),
  ];
  const relations = useQueries({ queries: sources.map((source) => entityListOptions(source)) });
  const relatedText = (field: string, value: unknown) => {
    const source = fieldRelation(config, field);
    const index = source ? sources.indexOf(source) : -1;
    const entity = index >= 0 ? relations[index]?.data?.find((record) => entityId(record) === value) : undefined;
    return entity ? entityLabel(entity) : String(value ?? "");
  };
  const [now] = useState(() => new Date());
  const today = vietnamLocalDateTime(now).slice(0, 10);
  const inThirtyDays = vietnamLocalDateTime(new Date(now.getTime() + 30 * 86400000)).slice(0, 10);
  const records = (all.data ?? []).filter((row) => {
    if (config.resource === "trip-drivers" && "driverId" in row) {
      return (
        (!params.get("driverId") || row.driverId === Number(params.get("driverId"))) &&
        (!params.get("tripId") || row.tripId === Number(params.get("tripId")))
      );
    }
    if (config.resource === "drivers" && "licenseExpiryOn" in row) {
      const expiry = row.licenseExpiryOn;
      switch (params.get("expiry")) {
        case "expired":
          return !!expiry && expiry < today;
        case "soon":
          return !!expiry && expiry >= today && expiry <= inThirtyDays;
        case "unknown":
          return !expiry;
      }
    }
    return true;
  });
  const selection = paged
    ? {
        page: Math.max(1, state.page),
        rows: server.data?.rows ?? [],
        allRows: server.data?.rows ?? [],
        total: server.data?.total ?? 0,
      }
    : selectEntityRows(records, config.columns, state, relatedText);
  const change = (updates: Record<string, string>, reset = true) => {
    const next = new URLSearchParams(params);
    Object.entries(updates).forEach(([key, value]) => (value ? next.set(key, value) : next.delete(key)));
    if (reset) next.delete("page");
    setParams(next, { replace: true });
  };
  return { ...state, ...selection, query, change };
}
