import type { ModuleConfig } from "../shared/types/module-config";
import { transportTitles } from "../navigation";
import { tripSchema } from "./schema";
import { tripsApi } from "./api";
import { txt, num, date, ref } from "../shared/forms/fields";
import { routesApi } from "../routes/api";
import { vehiclesApi } from "../vehicles/api";
import type { Trip } from "./types";
import { TripCreateSuggestions } from "./components/TripCreateSuggestions";

import { TripRelationOptions } from "./components/TripRelationOptions";

const fields = [
  txt("code"),
  ref("routeId", routesApi),
  { ...ref("vehicleId", vehiclesApi), optional: true },
  date("departureAt"),
  date("arrivalAt"),
  num("ticketPrice"),
];

export const tripsModule: ModuleConfig<"trips"> = {
  resource: "trips",
  api: tripsApi,
  title: transportTitles["trips"],
  singular: "chuyến xe",
  description: "Lập lịch vận hành, chọn tuyến đường và phương tiện cho chuyến.",
  columns: ["code", "routeId", "vehicleId", "departureAt", "ticketPrice", "bookedSeats", "status", "saleStatus"],
  fields,
  CreateFormExtension: TripCreateSuggestions,
  RelationOptions: TripRelationOptions,
  updateFields: fields,
  schema: tripSchema,
  updateSchema: tripSchema,
  canEdit: (entity) => (entity as Trip).status === "DRAFT",
  deleteDisabledReason: (entity) => {
    const trip = entity as Trip;
    if (trip.bookedSeats == null) return "Chưa xác minh được số chỗ đã đặt.";
    if (trip.bookedSeats > 0) return "Chuyến đã có khách đặt vé.";
    if (trip.status === "DRAFT" && trip.hasAssignments) return "Gỡ phân công tài xế trước khi xóa bản nháp.";
    if (trip.status !== "DRAFT") return "Chỉ có thể xóa chuyến ở trạng thái bản nháp.";
  },
  defaults: {
    code: "",
    routeId: "",
    vehicleId: "",
    departureAt: "",
    arrivalAt: "",
    ticketPrice: "",
  },
  statusOptions: ["DRAFT", "SCHEDULED", "RUNNING", "COMPLETED", "CANCELLED"],
  note: "Bản nháp có thể chưa phân xe. Khi công bố, sức chứa được chốt theo xe đã phân.",
};
