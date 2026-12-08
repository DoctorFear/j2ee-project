import { useId, useState, type ReactNode } from "react";
import { ArrowDown, ArrowUp, ArrowUpDown, ChevronLeft, ChevronRight } from "lucide-react";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { Button } from "@/components/ui/button";
import { EmptyState } from "@/components/shared/AsyncState";
import { AdminField } from "@/components/shared/AdminField";
import { NativeSelect } from "@/components/ui/native-select";
export interface Column<T> {
  key: string;
  label: string;
  sortable?: boolean;
  nowrap?: boolean;
  align?: "right";
  render: (row: T) => ReactNode;
}
export function DataTable<T>({
  rows,
  columns,
  rowKey,
  idLabel,
  actions,
  sort,
  onSort,
  caption,
  emptyDetail,
}: {
  rows: T[];
  columns: Column<T>[];
  rowKey: (row: T) => number | string;
  idLabel?: string;
  actions?: (row: T) => ReactNode;
  sort?: { key: string; desc: boolean };
  onSort?: (key: string) => void;
  caption: string;
  emptyDetail?: string;
}) {
  const [localIdSort, setLocalIdSort] = useState<{ key: "id"; desc: boolean }>();
  if (!rows.length) return <EmptyState detail={emptyDetail} />;
  const activeSort = onSort ? sort : localIdSort;
  const displayedRows =
    idLabel && !onSort && localIdSort
      ? [...rows].sort((a, b) => {
          const order = String(rowKey(a)).localeCompare(String(rowKey(b)), "vi", { numeric: true });
          return localIdSort.desc ? -order : order;
        })
      : rows;
  const visibleColumns: Column<T>[] = idLabel
    ? [
        {
          key: "id",
          label: idLabel,
          nowrap: true,
          render: (row) => <span className="text-xs tabular-nums text-muted-foreground">#{rowKey(row)}</span>,
        },
        ...columns,
      ]
    : columns;
  return (
    <Table className="admin-data-table">
      <caption className="sr-only">{caption}</caption>
      <TableHeader>
        <TableRow className="bg-muted/60 hover:bg-muted/60">
          {visibleColumns.map((col) => (
            <TableHead
              key={col.key}
              aria-sort={activeSort?.key === col.key ? (activeSort.desc ? "descending" : "ascending") : undefined}
              className={`h-11 whitespace-normal px-3 py-2 text-xs font-semibold text-muted-foreground ${col.align === "right" ? "text-right" : ""}`}
            >
              {(onSort && col.sortable !== false) || (idLabel && col.key === "id") ? (
                <button
                  type="button"
                  onClick={() => {
                    if (onSort) onSort(col.key);
                    else setLocalIdSort((current) => ({ key: "id", desc: current?.desc === false }));
                  }}
                  className="inline-flex items-center gap-1 border-0 bg-transparent p-0 text-start text-inherit"
                >
                  {col.label}
                  {activeSort?.key === col.key ? (
                    activeSort.desc ? (
                      <ArrowDown size={12} />
                    ) : (
                      <ArrowUp size={12} />
                    )
                  ) : (
                    <ArrowUpDown size={12} />
                  )}
                </button>
              ) : (
                col.label
              )}
            </TableHead>
          ))}
          {actions && <TableHead className="px-2 text-right text-xs 2xl:px-3">Thao tác</TableHead>}
        </TableRow>
      </TableHeader>
      <TableBody>
        {displayedRows.map((row) => (
          <TableRow key={rowKey(row)}>
            {visibleColumns.map((col) => (
              <TableCell
                key={col.key}
                className={`px-3 py-3 text-sm ${col.align === "right" ? "text-right tabular-nums" : ""}`}
              >
                <div
                  className={col.nowrap ? "whitespace-nowrap" : "max-w-80 whitespace-normal [overflow-wrap:anywhere]"}
                >
                  {col.render(row)}
                </div>
              </TableCell>
            ))}
            {actions && (
              <TableCell className="px-2 text-right 2xl:px-3">
                <div className="flex justify-end gap-1">{actions(row)}</div>
              </TableCell>
            )}
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}
export function TablePagination({
  page,
  pageSize,
  total,
  onPage,
  onPageSize,
  unit = "bản ghi",
}: {
  page: number;
  pageSize: number;
  total: number;
  onPage: (page: number) => void;
  onPageSize: (size: number) => void;
  unit?: string;
}) {
  const id = useId();
  const pages = Math.max(1, Math.ceil(total / pageSize));
  return (
    <nav aria-label="Phân trang" className="admin-pagination">
      <span className="admin-pagination-summary">
        {total ? `${(page - 1) * pageSize + 1}–${Math.min(page * pageSize, total)}` : "0"} /{" "}
        {total.toLocaleString("vi-VN")} {unit}
      </span>
      <AdminField id={id} label="Số dòng" className="admin-pagination-size">
        <NativeSelect id={id} size="sm" value={pageSize} onChange={(e) => onPageSize(Number(e.target.value))}>
          {[10, 25, 50].map((size) => (
            <option key={size}>{size}</option>
          ))}
        </NativeSelect>
      </AdminField>
      <div className="admin-pagination-navigation">
        <Button variant="outline" size="sm" disabled={page <= 1} onClick={() => onPage(page - 1)}>
          <ChevronLeft size={14} aria-hidden="true" />
          Trước
        </Button>
        <span aria-live="polite" className="tabular-nums">
          {page} / {pages}
        </span>
        <Button variant="outline" size="sm" disabled={page >= pages} onClick={() => onPage(page + 1)}>
          Sau
          <ChevronRight size={14} aria-hidden="true" />
        </Button>
      </div>
    </nav>
  );
}
