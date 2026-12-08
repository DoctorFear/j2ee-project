import { EntityListFilters } from "../components/EntityListFilters";
import { EntityRowActions } from "../components/EntityRowActions";
import { PageHeading } from "@/components/shared/PageHeading";
import { useEntityListPage } from "@/features/admin/transport/shared/hooks/useEntityListPage";
import { Link } from "react-router-dom";
import { useState, type ReactNode } from "react";
import { Plus, RefreshCw } from "lucide-react";
import { useToast } from "@/components/shared/toast/toast-context";
import { Button } from "@/components/ui/button";
import { TableLoadingState, ErrorState } from "@/components/shared/AsyncState";
import { DataTable, TablePagination } from "@/components/shared/DataTable";
import { labels } from "@/features/admin/transport/shared/constants/field-labels";
import { readField } from "@/features/admin/transport/shared/model/read-field";
import { entityId } from "@/features/admin/transport/shared/model/entity-id";
import type { TransportEntity } from "../../types";
import type { ModuleConfig } from "../types/module-config";
import { fieldRelation } from "../model/field-relation";
import { EntityValue } from "@/features/admin/transport/shared/components/EntityValue";
import { EntityFormDialog } from "@/features/admin/transport/shared/components/EntityFormDialog";
import { DeleteDialog } from "@/features/admin/transport/shared/components/DeleteDialog";

const numericColumns = new Set([
  "basePrice",
  "ticketPrice",
  "bookedSeats",
  "distanceKm",
  "durationMinutes",
  "capacity",
  "validTicketCount",
  "occupancyPercent",
  "collectedAmount",
  "refundedAmount",
]);

const primaryFields = new Set(["code", "name", "fullName", "licensePlate"]);

const compactColumns = new Set([
  "tripCode",
  "licensePlate",
  "licenseNumber",
  "basePrice",
  "ticketPrice",
  "collectedAmount",
  "refundedAmount",
]);

export function EntityListPage({
  config,
  filters,
  renderCell,
  renderRowActions,
  renderListActions,
  renderSummary,
}: {
  config: ModuleConfig;
  filters?: ReactNode;
  renderCell?: (row: TransportEntity, field: string) => ReactNode;
  renderRowActions?: (row: TransportEntity) => ReactNode;
  renderListActions?: (rows: TransportEntity[]) => ReactNode;
  renderSummary?: (rows: TransportEntity[]) => ReactNode;
}) {
  const [form, setForm] = useState<number | "create" | null>(null);
  const [deleting, setDeleting] = useState<TransportEntity | null>(null);
  const toast = useToast();

  const { query, q, status, sortKey, desc, pageSize, page, routeId, rows, allRows, total, change } =
    useEntityListPage(config);

  const complete = (message: string) => {
    setForm(null);
    setDeleting(null);
    toast.success(message);
  };

  return (
    <>
      <PageHeading
        className="admin-page-heading"
        title={config.title}
        description={config.description}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            {renderListActions?.(query.isSuccess ? allRows : [])}
            <Button onClick={() => setForm("create")}>
              <Plus size={16} />
              Thêm {config.singular}
            </Button>
          </div>
        }
      />
      {query.isSuccess && renderSummary?.(allRows)}
      <section className="admin-panel" aria-busy={query.isFetching}>
        <div className="admin-panel-heading">
          <div>
            <h2>Danh sách {config.singular}</h2>
            {query.isSuccess && (
              <p>
                {total.toLocaleString("vi-VN")} bản ghi{routeId ? " trên tuyến đã chọn" : ""}
              </p>
            )}
          </div>
          <Button variant="outline" size="sm" disabled={query.isFetching} onClick={() => void query.refetch()}>
            <RefreshCw size={14} className={query.isFetching ? "motion-safe:animate-spin" : ""} />
            Làm mới
          </Button>
        </div>
        <EntityListFilters config={config} q={q} status={status} change={change} filters={filters} />
        {query.isError ? (
          <ErrorState error={query.error} retry={() => void query.refetch()} />
        ) : query.isPending ? (
          <TableLoadingState />
        ) : (
          <>
            <DataTable
              rows={rows}
              rowKey={entityId}
              idLabel={config.resource === "trip-statistics" ? "ID chuyến" : "ID"}
              caption={config.title}
              emptyDetail="Thử thay đổi bộ lọc hoặc thêm bản ghi mới."
              columns={config.columns.map((field) => ({
                key: field,
                sortable: config.resource !== "trips" || field !== "bookedSeats",
                nowrap: compactColumns.has(field),
                align: numericColumns.has(field) ? "right" : undefined,
                label: config.resource === "trips" && field === "code" ? "Mã chuyến" : labels[field],
                render: (row: TransportEntity) => {
                  const display = renderCell?.(row, field) ?? (
                    <EntityValue field={field} value={readField(row, field)} relation={fieldRelation(config, field)} />
                  );
                  if ((field === "code" && config.resource === "routes") || field === "versionNo") {
                    return <span className="text-xs text-muted-foreground">{display}</span>;
                  }
                  return primaryFields.has(field) ? (
                    <Link className="admin-record-link" to={`/admin/${config.resource}/${entityId(row)}`}>
                      {display}
                    </Link>
                  ) : (
                    display
                  );
                },
              }))}
              sort={{ key: sortKey, desc }}
              onSort={(key) => change({ sort: key, direction: sortKey === key && !desc ? "desc" : "asc" })}
              actions={(row) => (
                <>
                  {renderRowActions?.(row)}
                  <EntityRowActions
                    config={config}
                    row={row}
                    onEdit={() => setForm(entityId(row))}
                    onDelete={() => setDeleting(row)}
                  />
                </>
              )}
            />
            <TablePagination
              page={page}
              pageSize={pageSize}
              total={total}
              onPage={(p) => change({ page: String(p) }, false)}
              onPageSize={(s) => change({ size: String(s) })}
            />
          </>
        )}
      </section>
      {form !== null && (
        <EntityFormDialog
          config={
            routeId && config.resource === "route-stops"
              ? { ...config, defaults: { ...config.defaults, routeId } }
              : config
          }
          editId={form === "create" ? undefined : form}
          onClose={() => setForm(null)}
          onSaved={() => complete("Đã lưu dữ liệu thành công.")}
        />
      )}
      {deleting && (
        <DeleteDialog
          config={config}
          entity={deleting}
          onClose={() => setDeleting(null)}
          onDeleted={() => complete("Đã xóa dữ liệu thành công.")}
        />
      )}
    </>
  );
}
