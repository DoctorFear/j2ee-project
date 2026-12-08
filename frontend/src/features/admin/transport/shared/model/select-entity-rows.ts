import { normalize } from "@/lib/text";
import { entityId } from "./entity-id";
import { enumLabels } from "../constants/enum-labels";
import { readField } from "./read-field";
import type { EntityListState } from "../types/entity-list-state";
import type { TransportEntity } from "../types/resource";

export function selectEntityRows<T extends TransportEntity>(
  records: readonly T[],
  columns: readonly string[],
  state: EntityListState,
  resolveText: (field: string, value: unknown) => string
) {
  const search = normalize(state.q.trim());
  const filtered = records.filter(
    (row) =>
      (!state.status || readField(row, "status") === state.status) &&
      (String(entityId(row)) === search.replace(/^#/, "") ||
        columns.some((field) => {
          const value = readField(row, field);
          return normalize(`${resolveText(field, value)} ${enumLabels[String(value)] ?? ""}`).includes(search);
        }))
  );
  const sorted = [...filtered].sort((a, b) => {
    const av = state.sortKey === "id" ? entityId(a) : readField(a, state.sortKey);
    const bv = state.sortKey === "id" ? entityId(b) : readField(b, state.sortKey);
    const result =
      typeof av === "number" && typeof bv === "number"
        ? av - bv
        : resolveText(state.sortKey, av).localeCompare(resolveText(state.sortKey, bv), "vi", {
            numeric: true,
          });
    return state.desc ? -result : result;
  });
  const page = Math.min(Math.max(1, state.page), Math.max(1, Math.ceil(sorted.length / state.pageSize)));
  return {
    rows: sorted.slice((page - 1) * state.pageSize, page * state.pageSize),
    allRows: sorted,
    total: sorted.length,
    page,
  };
}
