import { useId, type ReactNode } from "react";
import { Search } from "lucide-react";
import { AdminField } from "@/components/shared/AdminField";
import { Input } from "@/components/ui/input";
import { NativeSelect } from "@/components/ui/native-select";
import { enumLabels } from "../constants/enum-labels";
import type { ModuleConfig } from "../types/module-config";

export function EntityListFilters({
  config,
  q,
  status,
  change,
  filters,
  searchPlaceholder,
}: {
  config: Pick<ModuleConfig, "singular" | "statusOptions">;
  q: string;
  status: string;
  change: (updates: Record<string, string>) => void;
  filters?: ReactNode;
  searchPlaceholder?: string;
}) {
  const id = useId();
  return (
    <div className="admin-field-row border-t px-5 py-4" role="group" aria-label="Bộ lọc danh sách">
      <AdminField id={`${id}-search`} label="Tìm kiếm" width="search">
        <div className="admin-field-search">
          <Search size={16} aria-hidden="true" />
          <Input
            id={`${id}-search`}
            aria-label={searchPlaceholder ? `Tìm kiếm · ${searchPlaceholder}` : "Tìm kiếm trong danh sách"}
            placeholder={searchPlaceholder ?? `Tìm ${config.singular}…`}
            value={q}
            onChange={(e) => change({ q: e.target.value })}
          />
        </div>
      </AdminField>
      {config.statusOptions && (
        <AdminField id={`${id}-status`} label="Trạng thái">
          <NativeSelect
            id={`${id}-status`}
            aria-label="Lọc trạng thái"
            value={status}
            onChange={(e) => change({ status: e.target.value })}
          >
            <option value="">Tất cả trạng thái</option>
            {config.statusOptions.map((s) => (
              <option key={s} value={s}>
                {enumLabels[s]}
              </option>
            ))}
          </NativeSelect>
        </AdminField>
      )}
      {filters}
    </div>
  );
}
