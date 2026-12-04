import { apiClient } from "@/api/client";
import { createResourceApi } from "../shared/api/create-resource-api";
import type { FormValues } from "../shared/types/form";
import type { RouteStop } from "./types";
const base = createResourceApi("route-stops", ({ routeId }) => (routeId ? { routeId } : undefined));

async function savePosition(values: FormValues, id?: number) {
  const stops = await base.list({ routeId: Number(values.routeId) });
  if (id && !stops.some((s) => s.id === id)) return base.update!(id, values);
  const position = Number(values.stopOrder);
  const orderChanged = id
    ? stops.find((s) => s.id === id)?.stopOrder !== position
    : stops.some((s) => s.stopOrder === position);
  if (!orderChanged) return id ? base.update!(id, values) : base.create(values);
  return apiClient<RouteStop>("/route-stops/placement", {
    method: "POST",
    data: { id, stop: values, expectedOrder: stops.map((s) => s.id) },
  });
}
export const routeStopsApi = {
  ...base,
  create: (values: FormValues) => savePosition(values),
  update: (id: number, values: FormValues) => savePosition(values, id),
};
