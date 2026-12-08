// Tra cứu phương tiện, bến xe và chặng của chuyến
import type { RouteStop } from "@/features/customer/types/route-stop";
import type { Trip } from "@/features/customer/types/trip";
import type { CustomerJourney } from "@/features/customer/types/journey";
import { stations } from "@/features/customer/demo/stations";
import { vehicleTypes } from "@/features/customer/demo/vehicleTypes";

// Lấy trạm từ hành trình thực tế hoặc dữ liệu mẫu
export const station = (id: string, trip?: Trip) =>
  (trip as CustomerJourney | undefined)?.stations?.find((item) => item.id === id) ||
  stations.find((item) => item.id === id)!;

// Lấy cấu hình xe từ hành trình thực tế hoặc dữ liệu mẫu
export const vehicle = (trip: Trip) =>
  (trip as CustomerJourney).vehicle ||
  vehicleTypes.find((item) => item.id === trip.vehicleTypeId)!;
export function segment(trip: Trip, originId: string, destinationId: string) {
  const now = Date.now();
  let firstValid: { origin: RouteStop; destination: RouteStop } | null = null;
  for (const origin of trip.stops) {
    if (origin.stationId !== originId || !origin.active || origin.allowPickup === false) continue;
    const destination = trip.stops.find(
      (stop) => stop.stationId === destinationId && stop.order > origin.order &&
        stop.active && stop.allowDropOff !== false,
    );
    if (destination) {
      const part = { origin, destination };
      if (Date.parse(atStop(trip, origin)) > now) return part;
      firstValid ??= part;
    }
  }
  return firstValid;
}

// Tính giờ theo lần dừng cụ thể trong lộ trình.
export const atStop = (trip: Trip, stop: RouteStop) =>
  new Date(Date.parse(trip.departureAt) + stop.offsetMinutes * 60000).toISOString();

export function estimatedAtStop(trip: Trip, stop: RouteStop) {
  if (stop === trip.stops.at(-1) && trip.estimatedArrivalAt) {
    return trip.estimatedArrivalAt;
  }
  if (!trip.estimatedDepartureAt) return null;
  return new Date(
    Date.parse(trip.estimatedDepartureAt) + stop.offsetMinutes * 60000,
  ).toISOString();
}
