// Thông tin chuyến xe dùng chung các phân hệ
import type { RouteStop } from "@/features/customer/types/route-stop";
import type { Pricing } from "@/features/customer/types/pricing";
export type Trip = {
  rating: number;
  code: string;
  routeName: string;
  departureAt: string;
  estimatedDepartureAt?: string | null;
  estimatedArrivalAt?: string | null;
  stops: RouteStop[];
  vehicleTypeId: string;
  pricePerKm: number;
  pricing: Pricing;
  saleStatus: "OPEN" | "PAUSED";
  soldSeats: string[];
  heldSeats: string[];
};
