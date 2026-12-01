import { Link } from "react-router-dom";
import { Badge } from "@/components/ui/badge";
import { formatValue } from "../../shared/format/format-value";
import { EntityListPage } from "../../shared/pages/EntityListPage";
import { ExportTripStatisticsButton } from "../components/ExportTripStatisticsButton";
import { TripStatisticFilters } from "../components/TripStatisticFilters";
import { tripStatisticsModule } from "../module";
import { occupancyLevel } from "../occupancy";
import type { TripStatistic } from "../types";

export default function TripStatisticsPage() {
  return (
    <EntityListPage
      config={tripStatisticsModule}
      filters={<TripStatisticFilters />}
      renderListActions={(rows) => <ExportTripStatisticsButton rows={rows as TripStatistic[]} />}
      renderCell={(row, field) => {
        const statistic = row as TripStatistic;
        if (field === "tripCode") {
          return (
            <Link className="font-medium text-primary hover:underline" to={`/admin/trips/${statistic.tripId}`}>
              {statistic.tripCode}
            </Link>
          );
        }
        if (field !== "occupancyPercent" || statistic.occupancyPercent == null) return undefined;
        const level = occupancyLevel(statistic.occupancyPercent);
        return (
          <span className="inline-flex flex-wrap items-center gap-1.5 tabular-nums">
            {formatValue(field, statistic.occupancyPercent)}
            <Badge variant="secondary" className={level.style}>
              {level.label}
            </Badge>
          </span>
        );
      }}
    />
  );
}
