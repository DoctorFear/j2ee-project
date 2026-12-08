import { Badge } from "@/components/ui/badge";
import { enumLabels } from "../constants/enum-labels";

type StatusTone = "success" | "info" | "warning" | "danger" | "neutral";

const tones: Record<string, StatusTone> = {
  ACTIVE: "success",
  OPEN: "success",
  COMPLETED: "success",
  SCHEDULED: "info",
  RUNNING: "info",
  MAINTENANCE: "warning",
  PAUSED: "warning",
  CANCELLED: "danger",
};

export function StatusBadge({ value, tone = tones[value] ?? "neutral" }: { value: string; tone?: StatusTone }) {
  return (
    <Badge variant="secondary" data-tone={tone} className="admin-status-badge">
      <span aria-hidden="true" className="size-1.5 shrink-0 rounded-full bg-current" />
      {enumLabels[value] ?? value}
    </Badge>
  );
}
