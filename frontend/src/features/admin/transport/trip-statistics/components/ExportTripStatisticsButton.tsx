import { useState } from "react";
import { Download } from "lucide-react";
import { Button } from "@/components/ui/button";
import { labels } from "../../shared/constants/field-labels";
import { occupancyLevel } from "../occupancy";
import type { TripStatistic } from "../types";

export function ExportTripStatisticsButton({ rows }: { rows: TripStatistic[] }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(false);

  const download = async () => {
    setBusy(true);
    setError(false);
    try {
      const { default: writeXlsxFile } = await import("write-excel-file/browser");
      const headings = [
        labels.tripCode,
        labels.routeName,
        labels.departureAt,
        labels.validTicketCount,
        labels.capacitySnapshot,
        labels.occupancyPercent,
        "Mức lấp đầy",
        labels.collectedAmount,
        labels.refundedAmount,
        labels.updatedAt,
      ];
      const data = rows.map((row) => [
        row.tripCode,
        row.routeName,
        row.departureAt.replace("T", " ").slice(0, 19),
        row.validTicketCount,
        row.capacitySnapshot,
        row.occupancyPercent == null ? null : { value: row.occupancyPercent / 100, format: "0.00%" },
        row.occupancyPercent == null ? null : occupancyLevel(row.occupancyPercent).label,
        row.collectedAmount,
        row.refundedAmount,
        row.updatedAt?.replace("T", " ").slice(0, 19),
      ]);
      await writeXlsxFile([headings.map((value) => ({ value, fontWeight: "bold" })), ...data], {
        sheet: "Thống kê chuyến",
        columns: [24, 34, 23, 18, 25, 18, 18, 20, 20, 23].map((width) => ({ width })),
      }).toFile("thong-ke-chuyen.xlsx");
    } catch {
      setError(true);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-1">
      <Button variant="outline" disabled={!rows.length || busy} onClick={() => void download()}>
        <Download size={16} />
        {busy ? "Đang xuất…" : "Xuất Excel (.xlsx)"}
      </Button>
      {error && (
        <p role="alert" className="text-xs text-destructive">
          Không xuất được tệp Excel. Vui lòng thử lại.
        </p>
      )}
    </div>
  );
}
