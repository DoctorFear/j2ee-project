import { createResourceApi } from "../shared/api/create-resource-api";

export const tripStatisticsApi = createResourceApi("trip-statistics", ({ routeId, fromDate, toDate }) => ({
  routeId,
  fromDate,
  toDate,
}));
