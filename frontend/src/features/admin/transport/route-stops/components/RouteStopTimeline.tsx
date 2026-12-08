import { Link } from "react-router-dom";
import { Check, Minus } from "lucide-react";
import { EmptyState } from "@/components/shared/AsyncState";
import { EntityRowActions } from "../../shared/components/EntityRowActions";
import { formatValue } from "../../shared/format/format-value";
import type { Station } from "../../stations/types";
import { routeStopsModule } from "../module";
import type { RouteStop } from "../types";

function StopPermission({ label, allowed }: { label: string; allowed: boolean }) {
  return (
    <span className="inline-flex items-center gap-1">
      {allowed ? <Check size={14} aria-hidden="true" /> : <Minus size={14} aria-hidden="true" />}
      {label} {allowed ? "· Có" : "· Không"}
    </span>
  );
}

export function RouteStopTimeline({
  stops,
  stations,
  onEdit,
  onDelete,
}: {
  stops: RouteStop[];
  stations: ReadonlyMap<number, Station>;
  onEdit: (stop: RouteStop) => void;
  onDelete: (stop: RouteStop) => void;
}) {
  if (!stops.length) {
    return <EmptyState message="Tuyến này chưa có điểm dừng" detail="Thêm điểm đầu để thiết lập lộ trình." />;
  }
  return (
    <ol className="admin-timeline" aria-label="Các điểm dừng theo thứ tự">
      {stops.map((stop, index) => {
        const station = stations.get(stop.stationId);
        const position = index === 0 ? "Điểm đầu" : index === stops.length - 1 ? "Điểm cuối" : "Trung gian";
        return (
          <li key={stop.id} className="admin-timeline-item">
            <span className="admin-timeline-marker" aria-label={`Thứ tự ${stop.stopOrder}`}>
              {stop.stopOrder}
            </span>
            <div className="admin-timeline-stop">
              <div className="min-w-0">
                <small className="admin-record-meta">
                  {position} · Điểm dừng #{stop.id}
                </small>
                <Link className="admin-record-link text-base" to={`/admin/stations/${stop.stationId}`}>
                  {station?.name ?? "Chưa tải được tên trạm"}
                  <small className="admin-record-meta">Trạm #{stop.stationId}</small>
                </Link>
                <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-xs text-muted-foreground">
                  <span>
                    {formatValue("distanceKm", stop.distanceKm)} · {formatValue("offsetMinutes", stop.offsetMinutes)} từ
                    điểm đầu
                  </span>
                  <StopPermission label="Đón khách" allowed={stop.allowPickup} />
                  <StopPermission label="Trả khách" allowed={stop.allowDropOff} />
                </div>
              </div>
              <div className="flex items-start gap-1">
                <EntityRowActions
                  config={routeStopsModule}
                  row={stop}
                  onEdit={() => onEdit(stop)}
                  onDelete={() => onDelete(stop)}
                />
              </div>
            </div>
          </li>
        );
      })}
    </ol>
  );
}
