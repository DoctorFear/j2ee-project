// Quản lý tiêu chí và kết quả tìm chuyến khách hàng
import { useState } from "react";
import { useSearchParams } from "react-router-dom";
import { localDate, vietnamLocalDate } from "@/lib/localDate";
import { useClock } from "@/lib/useClock";
import useCustomerCatalog from "@/features/customer/search/useCustomerCatalog";
import { atStop, segment, vehicle } from "@/features/customer/model/trip";
import { fare } from "@/features/customer/model/pricing";
import { time } from "@/lib/format";
import type { SearchCriteria } from "@/features/customer/types/search";
import type { Trip } from "@/features/customer/types/trip";
const initial: SearchCriteria = {
  originId: "",
  destinationId: "",
  date: "",
  timeRanges: [],
  vehicleTypes: [],
  position: "",
  deck: "",
  minPrice: "",
  maxPrice: "",
  sort: "time",
};

// Kiểm tra chặng, ngày đón và áp dụng bộ lọc tìm kiếm
export default function useTripSearch() {
  const catalog = useCustomerCatalog();
  const { trips, stations } = catalog;
  const now = useClock();
  const [params, setParams] = useSearchParams();
  const searchKey = params.toString();
  const originParam = params.get("origin");
  const destinationParam = params.get("destination");
  const dateParam = params.get("date");
  const returnParam = params.get("return");
  const seed = {
    ...initial,
    originId: stations.find((station) => station.id === originParam)?.id ?? stations[0]?.id ?? "",
    destinationId: stations.find((station) => station.id === destinationParam)?.id ?? stations.at(-1)?.id ?? "",
    date: dateParam && /^\d{4}-\d{2}-\d{2}$/.test(dateParam) ? dateParam : vietnamLocalDate(now),
  };
  const [draft, setDraft] = useState<{ key: string; value: SearchCriteria }>();
  const [filters, setFilters] = useState(initial);
  const form = draft?.key === searchKey ? draft.value : seed;
  const criteria = { ...filters, originId: seed.originId, destinationId: seed.destinationId, date: seed.date };
  const [roundTripOverride, setRoundTripOverride] = useState<{ key: string; value: boolean }>();
  const roundTrip = roundTripOverride?.key === searchKey ? roundTripOverride.value : Boolean(returnParam);
  const [returnDraft, setReturnDraft] = useState<{ key: string; value: string }>();
  const returnDate = returnDraft?.key === searchKey ? returnDraft.value : (returnParam ?? vietnamLocalDate(now, 1));
  const [directionOverride, setDirectionOverride] = useState<{ key: string; value: "outbound" | "return" }>();
  const direction = roundTrip && directionOverride?.key === searchKey ? directionOverride.value : "outbound";
  const setDirection = (value: "outbound" | "return") => setDirectionOverride({ key: searchKey, value });
  const [error, setError] = useState("");
  const [modal, setModal] = useState<{
    trip: Trip;
    kind: "schedule" | "policy";
  } | null>(null);
  const origin = direction === "return" ? criteria.destinationId : criteria.originId;
  const destination = direction === "return" ? criteria.originId : criteria.destinationId;
  const day = direction === "return" ? (returnParam ?? returnDate) : criteria.date;

  // Lọc theo giờ đón ở chặng được chọn và các ghế còn trống
  const results = trips
    .filter((t) => {
      const part = segment(t, origin, destination, now.getTime());
      if (!part || !t.bookable || t.saleStatus !== "OPEN") return false;
      const pickup = atStop(t, part.origin);
      const price = fare(t, origin, destination);
      const hour = Number(time(pickup).split(":")[0]);
      const seats = vehicle(t).seats.filter((s) => !t.soldSeats.includes(s.code) && !t.heldSeats.includes(s.code));
      return (
        new Date(pickup).toLocaleDateString("en-CA", {
          timeZone: "Asia/Ho_Chi_Minh",
        }) === day &&
        Date.parse(pickup) > now.getTime() &&
        (!criteria.timeRanges.length || criteria.timeRanges.includes(Math.floor(hour / 6))) &&
        (!criteria.vehicleTypes.length || criteria.vehicleTypes.includes(t.vehicleTypeId)) &&
        (!criteria.minPrice || price >= Number(criteria.minPrice)) &&
        (!criteria.maxPrice || price <= Number(criteria.maxPrice)) &&
        seats.some(
          (s) =>
            (!criteria.deck || s.deck === criteria.deck) && (!criteria.position || s.position === criteria.position)
        )
      );
    })
    .sort((a, b) =>
      criteria.sort === "price"
        ? fare(a, origin, destination) - fare(b, origin, destination)
        : criteria.sort === "seats"
          ? vehicle(b).seats.length -
            b.soldSeats.length -
            b.heldSeats.length -
            (vehicle(a).seats.length - a.soldSeats.length - a.heldSeats.length)
          : Date.parse(atStop(a, segment(a, origin, destination, now.getTime())!.origin)) -
            Date.parse(atStop(b, segment(b, origin, destination, now.getTime())!.origin))
    );

  // Cập nhật một tiêu chí lọc và giữ các lựa chọn còn lại
  const update = <K extends keyof SearchCriteria>(key: K, value: SearchCriteria[K]) =>
    setFilters((previous) => ({ ...previous, [key]: value }));

  // Kiểm tra điểm đi đến và ngày trước khi tìm chuyến
  function search() {
    if (!form.originId || !form.destinationId || form.originId === form.destinationId) {
      setError("Vui lòng chọn hai bến xe khác nhau.");
      return;
    }
    if (!form.date || form.date < localDate() || (roundTrip && (!returnDate || returnDate < form.date))) {
      setError("Ngày đi không được ở quá khứ; ngày về phải từ ngày đi trở đi.");
      return;
    }
    setError("");
    const next = new URLSearchParams(params);
    next.set("origin", form.originId);
    next.set("destination", form.destinationId);
    next.set("date", form.date);
    if (roundTrip) next.set("return", returnDate);
    else next.delete("return");
    setDraft(undefined);
    setParams(next);
    setDirection("outbound");
  }

  function clearFilters() {
    setFilters(initial);
  }
  return {
    stations,
    vehicleTypes: [
      ...new Map(trips.map((trip) => [trip.vehicleTypeId, { ...trip.vehicle, id: trip.vehicleTypeId }])).values(),
    ],
    loading: catalog.loading,
    form,
    setForm: (value: SearchCriteria) => setDraft({ key: searchKey, value }),
    criteria,
    roundTrip,
    setRoundTrip: (value: boolean) => setRoundTripOverride({ key: searchKey, value }),
    returnDate,
    setReturnDate: (value: string) => setReturnDraft({ key: searchKey, value }),
    direction,
    setDirection,
    error: error || catalog.error,
    modal,
    setModal,
    origin,
    destination,
    day,
    results,
    update,
    search,
    clearFilters,
  };
}
