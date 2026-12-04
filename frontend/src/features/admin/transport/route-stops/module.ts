import { StopSuggestions } from "./components/StopSuggestions";
import type { ModuleConfig } from "../shared/types/module-config";
import { transportTitles } from "../navigation";
import { routeStopSchema } from "./schema";
import { routeStopsApi } from "./api";
import { num, ref } from "../shared/forms/fields";
import { routesApi } from "../routes/api";
import { stationsApi } from "../stations/api";

const fields = [
  ref("routeId", routesApi),
  ref("stationId", stationsApi),
  num("stopOrder"),
  num("distanceKm", "0.01"),
  num("offsetMinutes"),
  { name: "allowPickup", kind: "checkbox" as const },
  { name: "allowDropOff", kind: "checkbox" as const },
];

export const routeStopsModule: ModuleConfig<"route-stops"> = {
  CreateFormExtension: StopSuggestions,
  resource: "route-stops",
  api: routeStopsApi,
  defaultSort: "stopOrder",
  filterByRoute: true,
  title: transportTitles["route-stops"],
  singular: "điểm dừng",
  description: "Thiết lập thứ tự, khoảng cách và điểm đón trả trên từng tuyến.",
  columns: ["routeId", "stationId", "stopOrder", "distanceKm", "offsetMinutes", "allowPickup", "allowDropOff"],
  fields,
  updateFields: fields,
  schema: routeStopSchema,
  updateSchema: routeStopSchema,
  defaults: {
    routeId: "",
    stationId: "",
    stopOrder: 1,
    distanceKm: 0,
    offsetMinutes: 0,
    allowPickup: true,
    allowDropOff: false,
  },
  note: "Chọn thứ tự đã có để chèn hoặc di chuyển điểm. Kiểm tra lại mốc km, phút và quyền đón trả sau khi sắp xếp.",
};
