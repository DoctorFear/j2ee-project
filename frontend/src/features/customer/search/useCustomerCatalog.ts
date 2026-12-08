// Tải danh mục vận tải dùng cho các trang khách hàng
import { useEffect, useState } from "react";
import { bookingApi } from "@/features/customer/api/bookingApi";
import type { CustomerJourney } from "@/features/customer/types/journey";
import type { Station } from "@/features/customer/types/station";
export default function useCustomerCatalog() {
  const [trips, setTrips] = useState<CustomerJourney[]>([]);
  const [stations, setStations] = useState<Station[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  // Bỏ qua kết quả yêu cầu cũ khi người dùng rời trang
  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    Promise.all([bookingApi.trips(signal), bookingApi.stations(signal)])
      .then(([trips, stations]) => {
        if (!signal.aborted) {
          setTrips(trips);
          setStations(stations);
        }
      })
      .catch((error) => {
        if (!signal.aborted) setError(error instanceof Error ? error.message : "Không tải được danh mục chuyến xe.");
      })
      .finally(() => {
        if (!signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, []);
  return { trips, stations, loading, error };
}
