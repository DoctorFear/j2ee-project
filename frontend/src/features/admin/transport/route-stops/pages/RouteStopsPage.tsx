import { useState } from "react";
import { ChevronsDown, ChevronsUp, Plus, RefreshCw } from "lucide-react";
import { Accordion } from "radix-ui";
import { EmptyState, ErrorState, LoadingState } from "@/components/shared/AsyncState";
import { PageHeading } from "@/components/shared/PageHeading";
import { Button } from "@/components/ui/button";
import { normalize } from "@/lib/text";
import { routesApi } from "../../routes/api";
import { DeleteDialog } from "../../shared/components/DeleteDialog";
import { EntityFormDialog } from "../../shared/components/EntityFormDialog";
import { EntityListFilters } from "../../shared/components/EntityListFilters";
import { useEntityList } from "../../shared/hooks/useEntityList";
import { stationsApi } from "../../stations/api";
import { routeStopsApi } from "../api";
import { RouteStopGroup, type StopRow } from "../components/RouteStopGroup";
import { RouteStopRouteFilter } from "../components/RouteStopRouteFilter";
import { useRouteStopFilter } from "../hooks/useRouteStopFilter";
import { routeStopsModule } from "../module";
import type { RouteStop } from "../types";

const filters = { singular: routeStopsModule.singular, statusOptions: ["ACTIVE", "INACTIVE"] };

type StopForm = { routeId: string } | { editId: number };

export default function RouteStopsPage() {
  const [form, setForm] = useState<StopForm | null>(null);
  const [deleting, setDeleting] = useState<RouteStop | null>(null);
  const [notice, setNotice] = useState("");
  const [expanded, setExpanded] = useState<{ scope: string; routeIds: string[] }>();
  const { q, routeId, status, change } = useRouteStopFilter();
  const routes = useEntityList(routesApi);
  const stops = useEntityList(routeStopsApi);
  const stations = useEntityList(stationsApi);
  const queries = [routes, stops, stations];
  const error = queries.find((query) => query.isError)?.error;
  const pending = queries.some((query) => query.isPending);
  const fetching = queries.some((query) => query.isFetching);
  const refresh = () => void Promise.all(queries.map((query) => query.refetch()));

  const stationNames = new Map(stations.data?.map((station) => [station.id, station.name]));
  const stopsByRoute = new Map<number, RouteStop[]>();
  for (const stop of stops.data ?? []) {
    const routeStops = stopsByRoute.get(stop.routeId);
    if (routeStops) routeStops.push(stop);
    else stopsByRoute.set(stop.routeId, [stop]);
  }

  const keyword = normalize(q.trim().toLowerCase());
  const groups = (routes.data ?? [])
    .filter((route) => (!routeId || String(route.id) === routeId) && (!status || route.status === status))
    .flatMap((route) => {
      const routeStops = stopsByRoute.get(route.id) ?? [];
      const matchesRoute = normalize(`${route.code} ${route.name}`.toLowerCase()).includes(keyword);
      const rows = routeStops
        .sort((a, b) => a.stopOrder - b.stopOrder)
        .map<StopRow>((stop, index) => ({
          ...stop,
          stationName: stationNames.get(stop.stationId) ?? `#${stop.stationId}`,
          position: index === 0 ? "start" : index === routeStops.length - 1 ? "end" : "intermediate",
        }))
        .filter((stop) => matchesRoute || normalize(stop.stationName.toLowerCase()).includes(keyword));

      return matchesRoute || rows.length > 0 ? [{ route, rows, total: routeStops.length }] : [];
    });

  const visibleIds = groups.map(({ route }) => String(route.id));
  const scope = JSON.stringify([keyword, routeId, status]);
  const expandedIds = expanded?.scope === scope ? expanded.routeIds : keyword || routeId ? visibleIds : [];
  const toggleGroups = (routeIds: string[]) => setExpanded({ scope, routeIds });
  const createRouteId = form && "routeId" in form ? form.routeId : "";

  return (
    <>
      <PageHeading
        className="admin-page-heading"
        title={routeStopsModule.title}
        description={routeStopsModule.description}
        actions={
          <Button onClick={() => setForm({ routeId })}>
            <Plus size={16} />
            Thêm điểm dừng
          </Button>
        }
      />
      {notice && (
        <div
          role="status"
          className="mb-4 flex items-center justify-between rounded-lg border border-emerald-600/20 bg-emerald-500/10 px-4 py-3 text-sm text-emerald-700 dark:text-emerald-300"
        >
          {notice}
          <Button variant="ghost" size="sm" onClick={() => setNotice("")}>
            Đóng
          </Button>
        </div>
      )}
      <section className="admin-panel min-w-0" aria-labelledby="route-stop-list-heading">
        <div className="admin-panel-heading">
          <div>
            <h2 id="route-stop-list-heading">Các tuyến vận tải</h2>
            {!pending && !error && <p>{groups.length} tuyến</p>}
          </div>
          <Button variant="outline" size="sm" disabled={fetching} onClick={refresh}>
            <RefreshCw size={14} className={fetching ? "animate-spin" : ""} />
            Làm mới
          </Button>
        </div>
        <EntityListFilters
          config={filters}
          q={q}
          status={status}
          change={change}
          searchPlaceholder="Tìm mã tuyến, tên tuyến, tên điểm dừng…"
          filters={
            <RouteStopRouteFilter
              routes={routes.data ?? []}
              routeId={routeId}
              onChange={(value) => change({ routeId: value })}
            />
          }
        />
        {error ? (
          <ErrorState error={error} retry={refresh} />
        ) : pending ? (
          <LoadingState />
        ) : groups.length === 0 ? (
          <EmptyState message="Không tìm thấy tuyến phù hợp" detail="Thử từ khóa khác hoặc thay đổi bộ lọc." />
        ) : (
          <div className="space-y-3 border-t p-3 sm:p-5">
            <div className="flex flex-wrap items-center gap-2">
              <Button
                variant="outline"
                size="sm"
                disabled={visibleIds.every((id) => expandedIds.includes(id))}
                onClick={() => toggleGroups(visibleIds)}
              >
                <ChevronsDown size={15} />
                Mở rộng tất cả
              </Button>
              <Button
                variant="outline"
                size="sm"
                disabled={!visibleIds.some((id) => expandedIds.includes(id))}
                onClick={() => toggleGroups([])}
              >
                <ChevronsUp size={15} />
                Thu gọn tất cả
              </Button>
            </div>
            <Accordion.Root type="multiple" className="space-y-2" value={expandedIds} onValueChange={toggleGroups}>
              {groups.map(({ route, rows, total }) => (
                <RouteStopGroup
                  key={route.id}
                  route={route}
                  rows={rows}
                  total={total}
                  onAdd={() => setForm({ routeId: String(route.id) })}
                  onEdit={(stop) => setForm({ editId: stop.id })}
                  onDelete={setDeleting}
                />
              ))}
            </Accordion.Root>
          </div>
        )}
      </section>
      {form && (
        <EntityFormDialog
          config={
            createRouteId
              ? { ...routeStopsModule, defaults: { ...routeStopsModule.defaults, routeId: createRouteId } }
              : routeStopsModule
          }
          editId={"editId" in form ? form.editId : undefined}
          onClose={() => setForm(null)}
          onSaved={() => {
            setForm(null);
            setNotice("Đã lưu điểm dừng.");
          }}
        />
      )}
      {deleting && (
        <DeleteDialog
          config={routeStopsModule}
          entity={deleting}
          onClose={() => setDeleting(null)}
          onDeleted={() => {
            setDeleting(null);
            setNotice("Đã xóa điểm dừng.");
          }}
        />
      )}
    </>
  );
}
