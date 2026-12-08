// Gọi API danh mục, đặt chỗ, thanh toán và vé điện tử
import { apiClient } from "@/api/client";
import type { CustomerJourney, JourneyResponse } from "@/features/customer/types/journey";
import type { BookingOrder, PaymentSession, RefundStatus } from "@/features/customer/types/order";
import type { Contact } from "@/features/customer/types/contact";
import type { Station } from "@/features/customer/types/station";
import type { Ticket } from "@/features/customer/types/ticket";

// Chuyển dữ liệu API sang cấu trúc đang dùng của giao diện
export function journeyFromApi(raw: JourneyResponse): CustomerJourney {
  return {
    ...raw,
    saleStatus: raw.saleStatus === "OPEN" ? "OPEN" : "PAUSED",
    rating: 0,
    vehicleTypeId: raw.vehicle.name,
    pricePerKm: 0,
    pricing: { mode: "FIXED", fullRoutePrice: raw.ticketPrice },
    unitFare: raw.ticketPrice,
  };
}
export type CustomerTicket = Ticket & {
  trip: CustomerJourney;
  pickupAt: string;
  arrivalAt: string;
  pickupStopOrder?: number | null;
  dropOffStopOrder?: number | null;
  estimatedPickupAt?: string | null;
  estimatedDropOffAt?: string | null;
};
export const bookingApi = {
  stations: (signal?: AbortSignal) => apiClient<Station[]>("/bookings/catalog/stations", { authMode: "none", signal }),
  trips: async (signal?: AbortSignal) =>
    (await apiClient<JourneyResponse[]>("/bookings/catalog/trips", { authMode: "none", signal })).map(journeyFromApi),
  trip: async (code: string, signal?: AbortSignal) =>
    journeyFromApi(
      await apiClient<JourneyResponse>(`/bookings/catalog/trips/${encodeURIComponent(code)}`, {
        signal,
        authMode: "none",
      })
    ),
  hold: (tripCode: string, originId: string, destinationId: string, seatCodes: string[], contact: Contact) =>
    apiClient<BookingOrder>("/bookings/hold", {
      method: "POST",
      data: {
        tripCode,
        originId,
        destinationId,
        seatCodes,
        ...contact,
      },
    }),
  order: (id: string, signal?: AbortSignal) =>
    apiClient<BookingOrder>(`/bookings/${encodeURIComponent(id)}`, { signal }),
  release: (id: string) =>
    apiClient<boolean>(`/bookings/${encodeURIComponent(id)}/hold`, {
      method: "DELETE",
    }),
  pay: (id: string, signal?: AbortSignal) =>
    apiClient<PaymentSession>(`/bookings/${encodeURIComponent(id)}/pay`, {
      method: "POST",
      signal,
    }),
  simulatePay: (id: string) =>
    apiClient<BookingOrder>(`/bookings/${encodeURIComponent(id)}/simulate-pay`, {
      method: "POST",
    }),
  tickets: async (signal?: AbortSignal) =>
    (await apiClient<(Omit<CustomerTicket, "trip"> & { trip: JourneyResponse })[]>("/tickets/my", { signal })).map(
      (t) => ({ ...t, trip: journeyFromApi(t.trip) })
    ),
  cancel: (code: string) =>
    apiClient<RefundStatus>(`/tickets/${encodeURIComponent(code)}/cancel`, {
      method: "POST",
    }),
  refund: (code: string, signal?: AbortSignal) =>
    apiClient<RefundStatus | null>(`/tickets/${encodeURIComponent(code)}/refund`, { signal }),
};
