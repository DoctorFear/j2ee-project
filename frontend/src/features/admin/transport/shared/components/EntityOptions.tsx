import { NativeSelectOption } from "@/components/ui/native-select";
import { useEntityList } from "@/features/admin/transport/shared/hooks/useEntityList";
import { entityLabelWithId } from "@/features/admin/transport/shared/model/entity-label";
import { entityId } from "@/features/admin/transport/shared/model/entity-id";
import type { EntityApi } from "../types/entity-api";
import type { TransportEntity } from "../types/resource";

function renderOptionList(isPending: boolean, isError: boolean, rows: { entity: TransportEntity; suffix: string }[]) {
  if (isPending) return <option disabled>Đang tải…</option>;
  if (isError) return <option disabled>Không thể tải danh sách</option>;
  if (rows.length === 0) return <option disabled>Chưa có dữ liệu liên quan</option>;
  return rows.map(({ entity, suffix }) => (
    <NativeSelectOption key={entityId(entity)} value={entityId(entity)}>
      {entityLabelWithId(entity)}
      {suffix}
    </NativeSelectOption>
  ));
}

export function EntityOptions({ api }: { api: EntityApi }) {
  const query = useEntityList(api);
  const rows = (query.data ?? []).map((entity) => ({ entity, suffix: "" }));
  return <>{renderOptionList(query.isPending, query.isError, rows)}</>;
}
