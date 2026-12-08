import { StatusImpact } from "../dispatch/StatusImpact";
import type { ModuleConfig } from "../shared/types/module-config";
import { transportTitles } from "../navigation";
import { vehicleSchema, vehicleUpdateSchema } from "./schema";
import { vehiclesApi } from "./api";
import { txt, num, select } from "../shared/forms/fields";

export const vehiclesTypes = ["SEAT", "BERTH", "LIMOUSINE"];

const fields = [txt("licensePlate"), select("type", vehiclesTypes), num("capacity")];

export const vehiclesModule: ModuleConfig<"vehicles"> = {
  CreateFormExtension: StatusImpact,
  resource: "vehicles",
  api: vehiclesApi,
  title: transportTitles["vehicles"],
  singular: "phương tiện",
  description: "Theo dõi đội xe, loại dịch vụ và sức chứa khai thác.",
  columns: ["licensePlate", "type", "capacity", "status"],
  fields,
  updateFields: [...fields, select("status", ["ACTIVE", "MAINTENANCE", "INACTIVE"])],
  schema: vehicleSchema,
  updateSchema: vehicleUpdateSchema,
  defaults: { licensePlate: "", type: "BERTH", capacity: "" },
  statusOptions: ["ACTIVE", "MAINTENANCE", "INACTIVE"],
};
