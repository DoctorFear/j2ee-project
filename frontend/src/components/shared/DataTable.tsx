import type { ReactNode } from "react";
import { ArrowDown, ArrowUp, ArrowUpDown } from "lucide-react";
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
}: {
  rows: T[];
  columns: Column<T>[];
  rowKey: (row: T) => number | string;
  idLabel?: string;
  actions?: (row: T) => ReactNode;
  sort?: { key: string; desc: boolean };
  onSort?: (key: string) => void;
  caption: string;
}) {
  if (!rows.length) return <EmptyState />;
  const visibleColumns: Column<T>[] = idLabel
    ? [
        { key: "record-id", label: idLabel, sortable: false, nowrap: true, render: (row) => `#${rowKey(row)}` },
        ...columns,
      ]
    : columns;
  return (
    <Table>
      <caption className="sr-only">{caption}</caption>
      <TableHeader>
        <TableRow className="bg-muted/60 hover:bg-muted/60">
          {visibleColumns.map((col) => (
            <TableHead
              key={col.key}
              aria-sort={sort?.key === col.key ? (sort.desc ? "descending" : "ascending") : undefined}
              className="h-11 whitespace-nowrap px-2 text-xs font-medium text-muted-foreground 2xl:px-3"
            >
              {onSort && col.sortable !== false ? (
                <button
                  type="button"
                  onClick={() => onSort(col.key)}
                  className="inline-flex items-center gap-1.5 border-0 bg-transparent p-0 font-medium text-inherit"
                >
                  {col.label}
                  {sort?.key === col.key ? (
                    sort.desc ? (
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
        {rows.map((row) => (
          <TableRow key={rowKey(row)}>
            {visibleColumns.map((col) => (
              <TableCell key={col.key} className="px-2 py-3 text-sm 2xl:px-3">
                <div className={col.nowrap ? "whitespace-nowrap" : "max-w-72 whitespace-normal break-words"}>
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
}: {
  page: number;
  pageSize: number;
  total: number;
  onPage: (page: number) => void;
  onPageSize: (size: number) => void;
}) {
  const pages = Math.max(1, Math.ceil(total / pageSize));
  return (
    <div className="flex flex-wrap items-center justify-between gap-3 border-t px-5 py-4 text-xs text-muted-foreground">
      <span>
        {total ? `${(page - 1) * pageSize + 1}–${Math.min(page * pageSize, total)}` : "0"} / {total} bản ghi
      </span>
      <div className="flex flex-wrap items-end gap-2">
        <AdminField id="page-size" label="Số dòng">
          <NativeSelect id="page-size" value={pageSize} onChange={(e) => onPageSize(Number(e.target.value))}>
            {[10, 25, 50].map((size) => (
              <option key={size}>{size}</option>
            ))}
          </NativeSelect>
        </AdminField>
        <Button variant="outline" size="sm" disabled={page <= 1} onClick={() => onPage(page - 1)}>
          Trước
        </Button>
        <span className="pb-2">
          {page} / {pages}
        </span>
        <Button variant="outline" size="sm" disabled={page >= pages} onClick={() => onPage(page + 1)}>
          Sau
        </Button>
      </div>
    </div>
  );
}
