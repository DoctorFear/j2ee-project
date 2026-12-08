import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { ArrowUpRight, Plus, RefreshCw, Trash2 } from "lucide-react";
import { DropdownMenu } from "radix-ui";
import { ErrorState, TableLoadingState } from "@/components/shared/AsyncState";
import { DataTable, TablePagination, type Column } from "@/components/shared/DataTable";
import { PageHeading } from "@/components/shared/PageHeading";
import { useToast } from "@/components/shared/toast/toast-context";
import { Button } from "@/components/ui/button";
import { AdminField } from "@/components/shared/AdminField";
import { NativeSelect } from "@/components/ui/native-select";
import { DeleteDialog } from "../../shared/components/DeleteDialog";
import { EntityFormDialog } from "../../shared/components/EntityFormDialog";
import { EntityListFilters } from "../../shared/components/EntityListFilters";
import { ListFilter } from "../../shared/components/ListFilter";
import { EntityOptions } from "../../shared/components/EntityOptions";
import { StatusBadge } from "../../shared/components/StatusBadge";
import { RowActionDialogItem, RowActionMenu } from "../../shared/components/RowActionMenu";
import { useEntityList } from "../../shared/hooks/useEntityList";
import { readEntityListState } from "../../shared/model/read-list-state";
import { formatValue } from "../../shared/format/format-value";
import { driversApi } from "../../drivers/api";
import { routesApi } from "../../routes/api";
import { tripsApi } from "../../trips/api";
import { tripDriversApi } from "../api";
import { crewColumns, crewStatuses, selectCrewRows, type CrewRow } from "../crew-list";
import { tripDriversModule } from "../module";
import type { TripDriver } from "../types";

function CrewNames({ members }: { members: CrewRow["primary"] }) {
  if (!members.length) return <span className="text-muted-foreground">Chưa phân công</span>;
  return (
    <ul className="m-0 list-none space-y-1 p-0">
      {members.map(({ assignment, driver }) => (
        <li key={assignment.id}>
          <Link className="admin-record-link" to={`/admin/trip-drivers/${assignment.id}`}>
            {driver?.fullName ?? "Chưa tải được tên"}
            <small className="admin-record-meta">Phân công #{assignment.id}</small>
          </Link>
        </li>
      ))}
    </ul>
  );
}

const columns: Column<CrewRow>[] = [
  {
    key: "code",
    label: "Chuyến xe",
    render: ({ trip }) => (
      <Link className="admin-record-link" to={`/admin/trips/${trip.id}`}>
        {trip.code}
      </Link>
    ),
  },
  {
    key: "route",
    label: "Tuyến vận tải",
    render: ({ route, trip }) => (
      <Link className="admin-record-link" to={`/admin/routes/${trip.routeId}`}>
        {route?.name ?? "Chưa tải được tên tuyến"}
        <small className="admin-record-meta">
          {route && `${route.code} · v${route.versionNo} · `}#{trip.routeId}
        </small>
      </Link>
    ),
  },
  { key: "departureAt", label: "Giờ khởi hành", render: ({ trip }) => formatValue("departureAt", trip.departureAt) },
  { key: "primary", label: "Tài xế chính", render: ({ primary }) => <CrewNames members={primary} /> },
  { key: "relief", label: "Tài xế thay ca", render: ({ relief }) => <CrewNames members={relief} /> },
  {
    key: "crewStatus",
    label: "Tình trạng phân công",
    render: ({ status }) => (
      <StatusBadge value={crewStatuses[status]} tone={status === "assigned" ? "success" : "warning"} />
    ),
  },
];

export default function TripDriversPage() {
  const [params, setParams] = useSearchParams();
  const [formTripId, setFormTripId] = useState<string | null>(null);
  const [deleting, setDeleting] = useState<TripDriver | null>(null);
  const toast = useToast();
  const trips = useEntityList(tripsApi);
  const assignments = useEntityList(tripDriversApi);
  const drivers = useEntityList(driversApi);
  const routes = useEntityList(routesApi);
  const queries = [trips, assignments, drivers, routes];
  const pending = queries.some((query) => query.isPending);
  const fetching = queries.some((query) => query.isFetching);
  const error = queries.find((query) => query.isError)?.error;
  const refresh = () => void Promise.all(queries.map((query) => query.refetch()));
  const state = readEntityListState({ columns: crewColumns, defaultSort: "departureAt" }, params);
  const { rows, total, page } = selectCrewRows(
    trips.data ?? [],
    assignments.data ?? [],
    drivers.data ?? [],
    routes.data ?? [],
    state,
    { tripId: params.get("tripId"), driverId: params.get("driverId") }
  );
  const change = (updates: Record<string, string>, resetPage = true) => {
    const next = new URLSearchParams(params);
    if (resetPage) next.delete("page");
    for (const [key, value] of Object.entries(updates)) {
      if (value) next.set(key, value);
      else next.delete(key);
    }
    setParams(next, { replace: true });
  };

  return (
    <>
      <PageHeading
        className="admin-page-heading"
        title={tripDriversModule.title}
        description={tripDriversModule.description}
        actions={
          <Button onClick={() => setFormTripId(params.get("tripId") ?? "")}>
            <Plus size={16} /> Thêm phân công
          </Button>
        }
      />
      <section className="admin-panel" aria-busy={fetching}>
        <div className="admin-panel-heading">
          <h2>Danh sách theo chuyến</h2>
          <Button variant="outline" size="sm" disabled={fetching} onClick={refresh}>
            <RefreshCw size={14} /> Làm mới
          </Button>
        </div>
        <EntityListFilters
          config={tripDriversModule}
          q={state.q}
          status={state.status}
          change={change}
          searchPlaceholder="Mã chuyến, tuyến, tên tài xế…"
          filters={
            <>
              <AdminField id="crew-status" label="Tình trạng phân công">
                <NativeSelect
                  id="crew-status"
                  value={state.status}
                  onChange={(event) => change({ status: event.target.value })}
                >
                  <option value="">Tất cả tình trạng</option>
                  {Object.entries(crewStatuses).map(([value, label]) => (
                    <option key={value} value={value}>
                      {label}
                    </option>
                  ))}
                </NativeSelect>
              </AdminField>
              <ListFilter name="driverId" label="Tài xế">
                <EntityOptions api={driversApi} />
              </ListFilter>
              <ListFilter name="tripId" label="Chuyến">
                <EntityOptions api={tripsApi} />
              </ListFilter>
            </>
          }
        />
        {error ? (
          <ErrorState error={error} retry={refresh} />
        ) : pending ? (
          <TableLoadingState />
        ) : (
          <>
            <DataTable
              rows={rows}
              rowKey={({ trip }) => trip.id}
              idLabel="ID chuyến"
              caption="Phân công tài xế theo chuyến"
              emptyDetail="Thử đổi bộ lọc hoặc thêm chuyến tại mục Lịch chuyến."
              columns={columns}
              sort={{ key: state.sortKey, desc: state.desc }}
              onSort={(sort) => change({ sort, direction: sort === state.sortKey && !state.desc ? "desc" : "asc" })}
              actions={({ trip, primary, relief }) => (
                <>
                  {["DRAFT", "SCHEDULED"].includes(trip.status) && (
                    <Button size="sm" variant="ghost" onClick={() => setFormTripId(String(trip.id))}>
                      <Plus size={14} /> Phân công
                    </Button>
                  )}
                  <RowActionMenu label={`Thao tác với ${trip.code}`}>
                    <DropdownMenu.Item asChild>
                      <Link to={`/admin/trips/${trip.id}`}>
                        <ArrowUpRight size={14} /> Chi tiết chuyến
                      </Link>
                    </DropdownMenu.Item>
                    {[...primary, ...relief].map(({ assignment, driver }) => (
                      <RowActionDialogItem
                        key={assignment.id}
                        className="text-destructive"
                        disabled={
                          !["DRAFT", "SCHEDULED"].includes(trip.status) ||
                          (trip.status === "SCHEDULED" && assignment.role === "PRIMARY")
                        }
                        onSelect={() => setDeleting(assignment)}
                      >
                        <Trash2 size={14} /> Gỡ {driver?.fullName ?? `phân công #${assignment.id}`}
                      </RowActionDialogItem>
                    ))}
                    {trip.status === "SCHEDULED" && primary.length > 0 && (
                      <DropdownMenu.Label>Thay tài xế chính ở trang chi tiết chuyến.</DropdownMenu.Label>
                    )}
                  </RowActionMenu>
                </>
              )}
            />
            <TablePagination
              page={page}
              pageSize={state.pageSize}
              total={total}
              unit="chuyến"
              onPage={(value) => change({ page: String(value) }, false)}
              onPageSize={(value) => change({ size: String(value) })}
            />
          </>
        )}
      </section>
      {formTripId !== null && (
        <EntityFormDialog
          config={{
            ...tripDriversModule,
            defaults: { ...tripDriversModule.defaults, tripId: formTripId ? Number(formTripId) : "" },
          }}
          onClose={() => setFormTripId(null)}
          onSaved={() => {
            setFormTripId(null);
            toast.success("Đã lưu phân công tài xế.");
          }}
        />
      )}
      {deleting && (
        <DeleteDialog
          config={tripDriversModule}
          entity={deleting}
          recordLabel={drivers.data?.find((driver) => driver.id === deleting.driverId)?.fullName}
          onClose={() => setDeleting(null)}
          onDeleted={() => {
            setDeleting(null);
            toast.success("Đã gỡ phân công tài xế.");
          }}
        />
      )}
    </>
  );
}
