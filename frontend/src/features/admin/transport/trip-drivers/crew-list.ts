import { normalize } from "@/lib/text";
import type { Driver } from "../drivers/types";
import type { TransportRoute } from "../routes/types";
import { entityLabelWithId } from "../shared/model/entity-label";
import type { EntityListState } from "../shared/types/entity-list-state";
import type { Trip } from "../trips/types";
import type { TripDriver } from "./types";

export const crewStatuses = {
  missing: "Thiếu tài xế chính",
  ineligible: "Cần kiểm tra tổ lái",
  assigned: "Đã phân công",
} as const;

export const crewColumns = ["code", "route", "departureAt", "primary", "relief", "crewStatus"];

type CrewMember = { assignment: TripDriver; driver: Driver | undefined };
export type CrewRow = {
  trip: Trip;
  route: TransportRoute | undefined;
  primary: CrewMember[];
  relief: CrewMember[];
  status: keyof typeof crewStatuses;
};

export function selectCrewRows(
  trips: Trip[],
  assignments: TripDriver[],
  drivers: Driver[],
  routes: TransportRoute[],
  state: EntityListState,
  filters: { tripId: string | null; driverId: string | null }
) {
  const driversById = new Map(drivers.map((driver) => [driver.id, driver]));
  const routesById = new Map(routes.map((route) => [route.id, route]));
  const crewByTrip = new Map<number, CrewMember[]>();
  for (const assignment of assignments) {
    const member = { assignment, driver: driversById.get(assignment.driverId) };
    const crew = crewByTrip.get(assignment.tripId);
    if (crew) crew.push(member);
    else crewByTrip.set(assignment.tripId, [member]);
  }
  const names = (crew: CrewMember[]) => crew.map(({ driver }) => driver?.fullName ?? "").join(", ");
  const collator = new Intl.Collator("vi-VN", { numeric: true, sensitivity: "base" });
  const keyword = normalize(state.q.trim());
  const rows: CrewRow[] = [];
  for (const trip of trips) {
    if (filters.tripId && trip.id !== Number(filters.tripId)) continue;
    const crew = crewByTrip.get(trip.id) ?? [];
    if (filters.driverId && !crew.some(({ assignment }) => assignment.driverId === Number(filters.driverId))) continue;
    const primary = crew.filter(({ assignment }) => assignment.role === "PRIMARY");
    const relief = crew.filter(({ assignment }) => assignment.role === "RELIEF");
    const departure = trip.actualDepartureAt ?? trip.estimatedDepartureAt ?? trip.departureAt;
    const departureDay = departure.slice(0, 10);
    const ineligible = crew.some(
      ({ driver }) =>
        !driver || driver.status !== "ACTIVE" || (driver.licenseExpiryOn && driver.licenseExpiryOn < departureDay)
    );
    const status = primary.length === 0 ? "missing" : primary.length > 1 || ineligible ? "ineligible" : "assigned";
    if (state.status && state.status !== status) continue;

    const route = routesById.get(trip.routeId);
    const searchable = [
      trip.code,
      `#${trip.id}`,
      route && entityLabelWithId(route),
      names(crew),
      crewStatuses[status],
      ...crew.flatMap(({ assignment, driver }) => [`#${assignment.id}`, driver?.phone]),
    ];
    if (!searchable.some((value) => value && normalize(value).includes(keyword))) continue;
    rows.push({ trip, route, primary, relief, status });
  }

  const sortValue = (row: CrewRow) => {
    switch (state.sortKey) {
      case "code":
        return row.trip.code;
      case "route":
        return row.route?.name ?? "";
      case "primary":
        return names(row.primary);
      case "relief":
        return names(row.relief);
      case "crewStatus":
        return crewStatuses[row.status];
      default:
        return row.trip.departureAt;
    }
  };
  rows.sort((a, b) => {
    const order = state.sortKey === "id" ? a.trip.id - b.trip.id : collator.compare(sortValue(a), sortValue(b));
    return (state.desc ? -order : order) || a.trip.id - b.trip.id;
  });
  const page = Math.min(state.page, Math.max(1, Math.ceil(rows.length / state.pageSize)));
  return { rows: rows.slice((page - 1) * state.pageSize, page * state.pageSize), total: rows.length, page };
}
