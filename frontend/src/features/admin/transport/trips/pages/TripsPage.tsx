import { OccupancyBar } from "../../shared/components/OccupancyBar";
import { TripListFilters } from "../components/TripListFilters";
import { EntityListPage } from "../../shared/pages/EntityListPage";
import { PauseTripSalesButton } from "../components/PauseTripSalesButton";
import { tripsModule } from "../module";
import type { Trip } from "../types";

export default function TripsPage() {
  return (
    <EntityListPage
      config={tripsModule}
      filters={<TripListFilters />}
      renderCell={(row, field) => {
        if (field !== "bookedSeats") return undefined;
        const { bookedSeats, capacitySnapshot } = row as Trip;
        if (bookedSeats != null && capacitySnapshot && capacitySnapshot > 0) {
          return (
            <OccupancyBar
              percent={(100 * bookedSeats) / capacitySnapshot}
              label={`${bookedSeats} / ${capacitySnapshot}`}
            />
          );
        }
        return (
          <span title={bookedSeats == null ? "Chưa lấy được số chỗ đã đặt" : undefined}>
            {bookedSeats ?? "—"} / {capacitySnapshot ?? "—"}
          </span>
        );
      }}
      renderRowActions={(row) => <PauseTripSalesButton trip={row as Trip} />}
    />
  );
}
