import { useClock } from "@/lib/useClock";
import { StatusBadge } from "../../shared/components/StatusBadge";
import { formatValue } from "../../shared/format/format-value";
import type { Driver } from "../types";
import { licenseExpiryStatus } from "../license-expiry";
import { EntityListPage } from "../../shared/pages/EntityListPage";
import { ListFilter } from "../../shared/components/ListFilter";
import { driversModule } from "../module";
export default function DriversPage() {
  const now = useClock();
  return (
    <EntityListPage
      config={driversModule}
      renderCell={(row, field) => {
        if (field !== "licenseExpiryOn") return undefined;
        const expiry = (row as Driver).licenseExpiryOn;
        const status = licenseExpiryStatus(expiry, now);
        return (
          <div className="space-y-1">
            {expiry && <div>{formatValue(field, expiry)}</div>}
            {status === "expired" && <StatusBadge value="Đã hết hạn" tone="danger" />}
            {status === "soon" && <StatusBadge value="Hết hạn trong 30 ngày" tone="warning" />}
            {status === "unknown" && <span className="admin-record-meta">Chưa có ngày hết hạn</span>}
          </div>
        );
      }}
      filters={
        <ListFilter label="Hạn GPLX" name="expiry">
          <option value="expired">Đã hết hạn</option>
          <option value="soon">Hết hạn trong 30 ngày</option>
          <option value="unknown">Chưa có ngày hết hạn</option>
        </ListFilter>
      }
    />
  );
}
