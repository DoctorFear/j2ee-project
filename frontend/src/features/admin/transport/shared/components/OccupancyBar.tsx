import { formatValue } from "../format/format-value";

export function OccupancyBar({ percent, label }: { percent: number; label?: string }) {
  const text = formatValue("occupancyPercent", percent);
  return (
    <div className="admin-occupancy">
      <span>{label ?? text}</span>
      <progress
        className="admin-progress"
        aria-label={`Tỷ lệ lấp đầy ${text}`}
        value={Math.max(0, Math.min(100, percent))}
        max={100}
      />
      {label && <small className="admin-record-meta">{text} lấp đầy</small>}
    </div>
  );
}
