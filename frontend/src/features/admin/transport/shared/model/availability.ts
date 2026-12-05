import type { Driver } from "../../drivers/types";
import type { TripDriver } from "../../trip-drivers/types";
import type { Trip } from "../../trips/types";
import type { Vehicle } from "../../vehicles/types";

const RESERVED_STATUSES = new Set<Trip["status"]>(["SCHEDULED", "RUNNING"]);

function parseTimeMs(value?: string | null): number | null {
  if (!value) return null;
  const parsed = Date.parse(value);
  return Number.isFinite(parsed) ? parsed : null;
}

function tripRange(trip: Trip): [number, number] | null {
  const start = parseTimeMs(trip.estimatedDepartureAt ?? trip.departureAt);
  const end = parseTimeMs(trip.estimatedArrivalAt ?? trip.arrivalAt);
  if (start === null || end === null || end <= start) return null;
  return [start, end];
}

function overlaps(startA: number, endA: number, startB: number, endB: number): boolean {
  return startA < endB && startB < endA;
}

export interface AvailabilityTag {
  label: string;
  priority: number; // 0 = available, 1 = busy, 2 = inactive/maintenance
}

export function getVehicleAvailability(
  vehicle: Vehicle,
  departureAt: string | undefined,
  arrivalAt: string | undefined,
  trips: Trip[],
  ignoreTripId?: number,
): AvailabilityTag {
  if (vehicle.status === "MAINTENANCE") return { label: "Bảo trì", priority: 2 };
  if (vehicle.status !== "ACTIVE") return { label: "Ngưng hoạt động", priority: 2 };

  const start = parseTimeMs(departureAt);
  const end = parseTimeMs(arrivalAt);
  if (start === null || end === null || end <= start) {
    return { label: "Sẵn sàng", priority: 0 };
  }

  const conflict = trips.find((t) => {
    if (t.id === ignoreTripId || t.vehicleId !== vehicle.id || !RESERVED_STATUSES.has(t.status)) {
      return false;
    }
    const range = tripRange(t);
    return range !== null && overlaps(start, end, range[0], range[1]);
  });

  return conflict
    ? { label: `Bận: ${conflict.code}`, priority: 1 }
    : { label: "Rảnh", priority: 0 };
}

export function getDriverAvailability(
  driver: Driver,
  targetTripId: number | undefined,
  trips: Trip[],
  assignments: TripDriver[],
  ignoreAssignmentId?: number,
): AvailabilityTag {
  if (driver.status !== "ACTIVE") return { label: "Ngưng hoạt động", priority: 2 };

  const targetTrip = targetTripId !== undefined ? trips.find((t) => t.id === targetTripId) : undefined;
  const targetRange = targetTrip ? tripRange(targetTrip) : null;
  if (!targetTrip || !targetRange) {
    return { label: "Sẵn sàng", priority: 0 };
  }

  const tripById = new Map(trips.map((t) => [t.id, t]));
  const conflictAssignment = assignments.find((a) => {
    if (a.id === ignoreAssignmentId || a.driverId !== driver.id) return false;
    if (a.tripId === targetTrip.id) return true;
    const other = tripById.get(a.tripId);
    if (!other || !RESERVED_STATUSES.has(other.status)) return false;
    const otherRange = tripRange(other);
    return otherRange !== null && overlaps(targetRange[0], targetRange[1], otherRange[0], otherRange[1]);
  });

  if (!conflictAssignment) return { label: "Rảnh", priority: 0 };
  const conflictTrip = tripById.get(conflictAssignment.tripId);
  return {
    label: conflictTrip?.id === targetTrip.id ? "Đã gán chuyến này" : `Trùng ca: ${conflictTrip?.code ?? `#${conflictAssignment.tripId}`}`,
    priority: 1,
  };
}
