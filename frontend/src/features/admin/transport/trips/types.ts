export interface Trip {
  id: number;
  code: string;
  routeId: number;
  vehicleId: number | null;
  publishedAt: string | null;
  departureAt: string;
  arrivalAt: string;
  estimatedDepartureAt: string | null;
  estimatedArrivalAt: string | null;
  actualDepartureAt: string | null;
  actualArrivalAt: string | null;
  ticketPrice: number;
  capacitySnapshot: number | null;
  hasAssignments?: boolean;
  dispatchReady?: boolean;
  bookedSeats?: number | null;
  status: "DRAFT" | "SCHEDULED" | "RUNNING" | "COMPLETED" | "CANCELLED";
  saleStatus: "NOT_OPEN" | "OPEN" | "PAUSED" | "CLOSED";
}
import type { Seat } from "@/features/customer/types/seat";

export interface TripPassenger {
  ticketCode: string;
  seatCode: string;
  customerName: string;
  customerPhone: string;
  boarded: boolean;
}

export interface TripManifest {
  seats: Seat[];
  heldSeats: string[];
  passengers: TripPassenger[];
}
