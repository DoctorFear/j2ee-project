import { Link } from "react-router-dom";
import { OccupancyBar } from "../../shared/components/OccupancyBar";
import { StatusBadge } from "../../shared/components/StatusBadge";
import { formatMoney } from "../../shared/format/format-money";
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
      renderSummary={(rows) => <StatisticsSummary rows={rows as TripStatistic[]} />}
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
          <div className="flex flex-col items-end gap-1.5">
            <OccupancyBar percent={statistic.occupancyPercent} />
            <StatusBadge
              value={level.label}
              tone={level.label === "Cao" ? "success" : level.label === "Trung bình" ? "warning" : "neutral"}
            />
          </div>
        );
      }}
    />
  );
}

function StatisticsSummary({ rows }: { rows: TripStatistic[] }) {
  if (!rows.length) return null;
  const totals = rows.reduce(
    (result, row) => {
      result.collected += row.collectedAmount;
      result.refunded += row.refundedAmount;
      result.tickets += row.validTicketCount;
      if (row.capacitySnapshot && row.capacitySnapshot > 0) {
        result.capacity += row.capacitySnapshot;
        result.ticketsWithCapacity += row.validTicketCount;
      }
      return result;
    },
    { collected: 0, refunded: 0, tickets: 0, capacity: 0, ticketsWithCapacity: 0 }
  );
  const metrics = [
    { label: "Doanh thu ròng", value: formatMoney(totals.collected - totals.refunded) },
    { label: "Vé hợp lệ", value: totals.tickets.toLocaleString("vi-VN") },
    {
      label: "Lấp đầy trên chuyến có sức chứa",
      value: totals.capacity
        ? formatValue("occupancyPercent", (100 * totals.ticketsWithCapacity) / totals.capacity)
        : "—",
    },
    { label: "Tiền hoàn", value: formatMoney(totals.refunded) },
  ];
  return (
    <dl className="admin-stat-grid m-0" aria-label="Tổng hợp theo bộ lọc">
      {metrics.map(({ label, value }) => (
        <div key={label} className="admin-panel admin-stat">
          <dt className="text-xs font-medium text-muted-foreground">{label}</dt>
          <dd className="admin-stat-value mb-0">{value}</dd>
        </div>
      ))}
    </dl>
  );
}
