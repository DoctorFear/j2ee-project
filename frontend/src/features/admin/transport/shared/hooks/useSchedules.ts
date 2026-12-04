import { useQuery } from "@tanstack/react-query";
import { apiClient } from "@/api/client";
import type { Trip } from "../../trips/types";

export function useSchedules() {
  return useQuery({
    queryKey: ["transport", "dispatch-schedules"],
    queryFn: ({ signal }) => apiClient<Trip[]>("/trips", { signal }),
    staleTime: 60000,
  });
}

export function overlaps(trip: Trip, other: Trip) {
  const start = (t: Trip) => t.actualDepartureAt ?? t.estimatedDepartureAt ?? t.departureAt;
  const end = (t: Trip) => t.estimatedArrivalAt ?? t.arrivalAt;
  return (
    other.id !== trip.id &&
    ["SCHEDULED", "RUNNING"].includes(other.status) &&
    start(trip) < end(other) &&
    start(other) < end(trip)
  );
}
