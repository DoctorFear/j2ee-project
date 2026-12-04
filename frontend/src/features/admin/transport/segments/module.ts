import { z } from "zod";
import { stationsApi } from "../stations/api";
import { createResourceApi } from "../shared/api/create-resource-api";
import { num, ref } from "../shared/forms/fields";
import { id, int } from "../shared/validation/fields";
import type { ModuleConfig } from "../shared/types/module-config";
export const segmentsApi = createResourceApi("segments", undefined, "/stations/segments");
const schema = z
  .object({
    fromStationId: id,
    toStationId: id,
    distanceKm: z.number().positive().max(99999999.99).multipleOf(0.01),
    durationMinutes: int.positive(),
  })
  .refine((v) => v.fromStationId !== v.toStationId, { path: ["toStationId"], message: "Hai trạm phải khác nhau." });
export const segmentsModule: ModuleConfig<"segments"> = {
  resource: "segments",
  api: segmentsApi,
  title: "Đoạn đường mẫu",
  singular: "đoạn đường",
  description: "Khoảng cách và thời gian di chuyển giữa hai trạm theo chiều khai thác.",
  columns: ["fromStationId", "toStationId", "distanceKm", "durationMinutes"],
  fields: [
    ref("fromStationId", stationsApi),
    ref("toStationId", stationsApi),
    num("distanceKm", "0.01"),
    num("durationMinutes"),
  ],
  schema,
  updateSchema: schema,
  defaults: { fromStationId: "", toStationId: "", distanceKm: "", durationMinutes: "" },
};
