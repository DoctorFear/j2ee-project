import { useState } from "react";
import { ArrowRight, Plus, RefreshCw } from "lucide-react";
import { Link } from "react-router-dom";
import { EmptyState, ErrorState, TableLoadingState } from "@/components/shared/AsyncState";
import { PageHeading } from "@/components/shared/PageHeading";
import { useToast } from "@/components/shared/toast/toast-context";
import { Button } from "@/components/ui/button";
import { normalize } from "@/lib/text";
import { routesApi } from "../../routes/api";
import { DeleteDialog } from "../../shared/components/DeleteDialog";
import { EntityFormDialog } from "../../shared/components/EntityFormDialog";
import { EntityListFilters } from "../../shared/components/EntityListFilters";
import { StatusBadge } from "../../shared/components/StatusBadge";
import { entityLabelWithId } from "../../shared/model/entity-label";
import { useEntityList } from "../../shared/hooks/useEntityList";
import { stationsApi } from "../../stations/api";
import { routeStopsApi } from "../api";
import { RouteStopTimeline } from "../components/RouteStopTimeline";
import { RouteStopRouteFilter } from "../components/RouteStopRouteFilter";
import { useRouteStopFilter } from "../hooks/useRouteStopFilter";
import { routeStopsModule } from "../module";
import type { RouteStop } from "../types";

const filters = { singular: routeStopsModule.singular, statusOptions: ["ACTIVE", "INACTIVE"] };

type StopForm = { routeId: string } | { editId: number };

export default function RouteStopsPage() {
  const [form, setForm] = useState<StopForm | null>(null);
  const [deleting, setDeleting] = useState<RouteStop | null>(null);
  const toast = useToast();
  const { q, routeId, selectedId, status, change } = useRouteStopFilter();
  const routes = useEntityList(routesApi);
  const stops = useEntityList(routeStopsApi);
  const stations = useEntityList(stationsApi);
  const queries = [routes, stops, stations];
  const error = queries.find((query) => query.isError)?.error;
  const pending = queries.some((query) => query.isPending);
  const fetching = queries.some((query) => query.isFetching);
  const refresh = () => void Promise.all(queries.map((query) => query.refetch()));

  const stationsById = new Map(stations.data?.map((station) => [station.id, station]));
  const stopsByRoute = new Map<number, RouteStop[]>();
  for (const stop of stops.data ?? []) {
    const routeStops = stopsByRoute.get(stop.routeId);
    if (routeStops) routeStops.push(stop);
    else stopsByRoute.set(stop.routeId, [stop]);
  }

  const keyword = normalize(q.trim());
  const matchingRoutes = (routes.data ?? []).filter(
    (route) =>
      (!routeId || String(route.id) === routeId) &&
      (!status || route.status === status) &&
      (normalize(entityLabelWithId(route)).includes(keyword) ||
        stopsByRoute
          .get(route.id)
          ?.some((stop) => normalize(stationsById.get(stop.stationId)?.name ?? "").includes(keyword)))
  );
  const selected = matchingRoutes.find((route) => String(route.id) === selectedId) ?? matchingRoutes[0];
  const selectedStops = [...(selected ? (stopsByRoute.get(selected.id) ?? []) : [])].sort(
    (a, b) => a.stopOrder - b.stopOrder
  );
  const createRouteId = form && "routeId" in form ? form.routeId : "";

  return (
    <>
      <PageHeading
        className="admin-page-heading"
        title={routeStopsModule.title}
        description={routeStopsModule.description}
        actions={
          <Button onClick={() => setForm({ routeId: selected ? String(selected.id) : routeId })}>
            <Plus size={16} /> Thêm điểm dừng
          </Button>
        }
      />
      <section className="admin-panel min-w-0" aria-labelledby="route-stop-list-heading" aria-busy={fetching}>
        <div className="admin-panel-heading">
          <div>
            <h2 id="route-stop-list-heading">Các tuyến vận tải</h2>
            {!pending && !error && <p>{matchingRoutes.length.toLocaleString("vi-VN")} tuyến</p>}
          </div>
          <Button variant="outline" size="sm" disabled={fetching} onClick={refresh}>
            <RefreshCw size={14} /> Làm mới
          </Button>
        </div>
        <EntityListFilters
          config={filters}
          q={q}
          status={status}
          change={change}
          searchPlaceholder="Mã tuyến, tên tuyến, tên điểm dừng…"
          filters={
            <RouteStopRouteFilter
              routes={routes.data ?? []}
              routeId={routeId}
              onChange={(value) => change({ routeId: value, selected: "" })}
            />
          }
        />
        {error ? (
          <ErrorState error={error} retry={refresh} />
        ) : pending ? (
          <TableLoadingState />
        ) : !selected ? (
          <EmptyState message="Không tìm thấy tuyến phù hợp" detail="Thử từ khóa khác hoặc thay đổi bộ lọc." />
        ) : (
          <div className="admin-route-layout">
            <nav className="admin-route-list" aria-label="Chọn tuyến vận tải">
              {matchingRoutes.map((route) => (
                <button
                  key={route.id}
                  type="button"
                  className="admin-route-selector"
                  aria-current={route.id === selected.id ? "true" : undefined}
                  onClick={() => change({ selected: String(route.id) })}
                >
                  <span className="min-w-0">
                    <strong>{route.name}</strong>
                    <small className="admin-record-meta">
                      {route.code} · v{route.versionNo} · #{route.id}
                    </small>
                    <small className="admin-record-meta">{stopsByRoute.get(route.id)?.length ?? 0} điểm dừng</small>
                  </span>
                  <ArrowRight size={15} aria-hidden="true" className="shrink-0" />
                </button>
              ))}
            </nav>
            <section className="min-w-0" aria-label={`Lộ trình của ${selected.name}`}>
              <div className="admin-panel-heading flex-wrap border-b">
                <div>
                  <h2>{selected.name}</h2>
                  <p>
                    {selected.code} · Phiên bản {selected.versionNo} · {selectedStops.length} điểm dừng
                  </p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <StatusBadge value={selected.status} />
                  <Button size="sm" variant="outline" asChild>
                    <Link to={`/admin/routes/${selected.id}`}>Chi tiết tuyến</Link>
                  </Button>
                </div>
              </div>
              <RouteStopTimeline
                stops={selectedStops}
                stations={stationsById}
                onEdit={(stop) => setForm({ editId: stop.id })}
                onDelete={setDeleting}
              />
            </section>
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
            toast.success("Đã lưu điểm dừng.");
          }}
        />
      )}
      {deleting && (
        <DeleteDialog
          config={routeStopsModule}
          entity={deleting}
          recordLabel={stationsById.get(deleting.stationId)?.name}
          onClose={() => setDeleting(null)}
          onDeleted={() => {
            setDeleting(null);
            toast.success("Đã xóa điểm dừng.");
          }}
        />
      )}
    </>
  );
}
