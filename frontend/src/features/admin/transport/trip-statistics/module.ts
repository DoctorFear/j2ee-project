import { ManualStatisticForm } from "./components/ManualStatisticForm";
import type { ModuleConfig } from "../shared/types/module-config";
import { transportTitles } from "../navigation";
import { statisticSchema } from "./schema";
import { tripStatisticsApi } from "./api";
import { num, ref } from "../shared/forms/fields";
import { tripsApi } from "../trips/api";

export const tripStatisticsModule: ModuleConfig<"trip-statistics"> = {
  Editor: ManualStatisticForm,
  resource: "trip-statistics",
  api: tripStatisticsApi,
  title: transportTitles["trip-statistics"],
  singular: "bản thống kê",
  description: "Đối soát số vé hợp lệ, tiền thu và hoàn theo từng chuyến xe.",
  columns: [
    "tripCode",
    "routeName",
    "departureAt",
    "validTicketCount",
    "occupancyPercent",
    "collectedAmount",
    "refundedAmount",
    "updatedAt",
    "source",
    "bookingObservedAt",
  ],
  defaultSort: "departureAt",
  filterByRoute: true,
  filterByDepartureDate: true,
  fields: [ref("tripId", tripsApi), num("validTicketCount"), num("collectedAmount"), num("refundedAmount")],
  schema: statisticSchema,
  defaults: { tripId: "", validTicketCount: 0, collectedAmount: 0, refundedAmount: 0 },
  updateSchema: statisticSchema,
  canEdit: (row) => "source" in row && row.source === "MANUAL",
  canDelete: false,
  note: "Mỗi chuyến chỉ có một bản thống kê đối soát được đối soát tự động hoặc khởi tạo theo từng chuyến.",
};
