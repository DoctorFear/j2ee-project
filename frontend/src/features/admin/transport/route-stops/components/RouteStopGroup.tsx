import { Link } from "react-router-dom";
import { Check, ChevronDown, Circle, Flag, MapPin, Minus, Plus } from "lucide-react";
import { Accordion } from "radix-ui";
import { DataTable, type Column } from "@/components/shared/DataTable";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import type { TransportRoute } from "../../routes/types";
import { EntityRowActions } from "../../shared/components/EntityRowActions";
import { EntityValue } from "../../shared/components/EntityValue";
import { StatusBadge } from "../../shared/components/StatusBadge";
import { labels } from "../../shared/constants/field-labels";
import { entityLabel } from "../../shared/model/entity-label";
import { routeStopsModule } from "../module";
import type { RouteStop } from "../types";

const positions = {
  start: { label: "Điểm đầu", icon: MapPin, tone: "bg-emerald-500/10 text-emerald-700 dark:text-emerald-300" },
  intermediate: { label: "Trung gian", icon: Circle, tone: "bg-muted text-muted-foreground" },
  end: { label: "Điểm cuối", icon: Flag, tone: "bg-amber-500/10 text-amber-800 dark:text-amber-300" },
};

export type StopRow = RouteStop & { stationName: string; position: keyof typeof positions };

function StopPermission({ allowed }: { allowed: boolean }) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 ${allowed ? "text-emerald-700 dark:text-emerald-300" : "text-muted-foreground"}`}
    >
      {allowed ? <Check size={14} aria-hidden="true" /> : <Minus size={14} aria-hidden="true" />}
      {allowed ? "Có" : "Không"}
    </span>
  );
}

const columns: Column<StopRow>[] = [
  {
    key: "stopOrder",
    label: "Thứ tự",
    render: (stop) => <span className="tabular-nums">{stop.stopOrder}</span>,
  },
  {
    key: "stationId",
    label: labels.stationId,
    render: (stop) => (
      <Link
        className="block w-max max-w-36 whitespace-normal break-words font-medium text-primary hover:underline sm:max-w-44"
        to={`/admin/stations/${stop.stationId}`}
      >
        {stop.stationName !== `#${stop.stationId}` && `#${stop.stationId} · `}
        {stop.stationName}
      </Link>
    ),
  },
  {
    key: "position",
    label: "Vị trí",
    render: ({ position }) => {
      const { label, icon: Icon, tone } = positions[position];
      return (
        <Badge variant="secondary" className={`gap-1.5 border-0 font-medium ${tone}`}>
          <Icon size={12} aria-hidden="true" />
          {label}
        </Badge>
      );
    },
  },
  ...(["distanceKm", "offsetMinutes"] as const).map((key) => ({
    key,
    label: labels[key],
    render: (stop: StopRow) => <EntityValue field={key} value={stop[key]} />,
  })),
  { key: "allowPickup", label: "Đón khách", render: (stop) => <StopPermission allowed={stop.allowPickup} /> },
  { key: "allowDropOff", label: "Trả khách", render: (stop) => <StopPermission allowed={stop.allowDropOff} /> },
];

export function RouteStopGroup({
  route,
  rows,
  total,
  onAdd,
  onEdit,
  onDelete,
}: {
  route: TransportRoute;
  rows: StopRow[];
  total: number;
  onAdd: () => void;
  onEdit: (stop: RouteStop) => void;
  onDelete: (stop: RouteStop) => void;
}) {
  return (
    <Accordion.Item value={String(route.id)} className="min-w-0 rounded-lg border bg-card">
      <Accordion.Header>
        <Accordion.Trigger className="group flex w-full items-center gap-3 rounded-lg px-4 py-3 text-left hover:bg-muted/60 focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-ring sm:gap-4">
          <ChevronDown
            size={17}
            aria-hidden="true"
            className="shrink-0 text-muted-foreground transition-transform motion-reduce:transition-none group-data-[state=open]:rotate-180"
          />
          <span className="flex min-w-0 flex-1 flex-wrap items-center justify-between gap-x-5 gap-y-2">
            <span className="flex min-w-0 flex-col gap-0.5">
              <span className="break-words text-xs font-medium text-muted-foreground">
                #{route.id} · {route.code} · v{route.versionNo}
              </span>
              <span className="break-words text-sm font-semibold text-foreground">{route.name}</span>
            </span>
            <span className="flex flex-wrap items-center gap-x-3 gap-y-1">
              <StatusBadge value={route.status} />
              <span className="text-xs font-medium tabular-nums text-muted-foreground">{total} điểm dừng</span>
            </span>
          </span>
        </Accordion.Trigger>
      </Accordion.Header>
      <Accordion.Content className="min-w-0 border-t">
        <div className="flex flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2.5">
          {total === 0 && <p className="text-sm text-muted-foreground">Tuyến này chưa có điểm dừng.</p>}
          {rows.length < total && (
            <p className="text-sm text-muted-foreground">
              {rows.length}/{total} điểm dừng khớp
            </p>
          )}
          <Button className="ml-auto" size="sm" variant="outline" onClick={onAdd}>
            <Plus size={14} />
            Thêm điểm dừng
          </Button>
        </div>
        {rows.length > 0 && (
          <DataTable
            caption={`Điểm dừng của ${entityLabel(route)}`}
            rows={rows}
            columns={columns}
            sort={{ key: "stopOrder", desc: false }}
            rowKey={(stop) => stop.id}
            idLabel="ID"
            actions={(stop) => (
              <EntityRowActions
                config={routeStopsModule}
                row={stop}
                onEdit={() => onEdit(stop)}
                onDelete={() => onDelete(stop)}
              />
            )}
          />
        )}
      </Accordion.Content>
    </Accordion.Item>
  );
}
