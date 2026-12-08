// Thông tin chuyến và danh mục lấy từ dịch vụ đặt vé
import type { Trip } from "@/features/customer/types/trip";
import type { Station } from "@/features/customer/types/station";
import type { VehicleType } from "@/features/customer/types/vehicle";
export type CustomerJourney = Trip & {
  stations: Station[];
  vehicle: VehicleType;
  unitFare: number;
  arrivalAt: string;
  status: string;
  bookable: boolean;
};
export type JourneyResponse = {
  code: string;
  routeName: string;
  departureAt: string;
  estimatedDepartureAt?: string | null;
  estimatedArrivalAt?: string | null;
  arrivalAt: string;
  status: string;
  saleStatus: string;
  ticketPrice: number;
  bookable: boolean;
  stops: (Trip["stops"][number] & {
    allowPickup: boolean;
    allowDropOff: boolean;
  })[];
  stations: Station[];
  vehicle: VehicleType;
  soldSeats: string[];
  heldSeats: string[];
};
