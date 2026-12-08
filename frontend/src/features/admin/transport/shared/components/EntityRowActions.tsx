import { Link } from "react-router-dom";
import { ArrowUpRight, Pencil, Trash2 } from "lucide-react";
import { DropdownMenu } from "radix-ui";
import { Button } from "@/components/ui/button";
import { entityLabel } from "../model/entity-label";
import { entityId } from "../model/entity-id";
import type { ModuleConfig } from "../types/module-config";
import type { TransportEntity } from "../types/resource";
import { RowActionDialogItem, RowActionMenu } from "./RowActionMenu";

export function EntityRowActions({
  config,
  row,
  onEdit,
  onDelete,
}: {
  config: ModuleConfig;
  row: TransportEntity;
  onEdit: () => void;
  onDelete: () => void;
}) {
  const canEdit = typeof config.canEdit === "function" ? config.canEdit(row) : Boolean(config.updateSchema);
  const canDelete = typeof config.canDelete === "function" ? config.canDelete(row) : config.canDelete !== false;
  const deleteDisabledReason = config.deleteDisabledReason?.(row);
  const label = entityLabel(row);

  return (
    <>
      <Button size="icon-sm" variant="ghost" asChild>
        <Link
          title={`Chi tiết ${label}`}
          aria-label={`Chi tiết ${label}`}
          to={`/admin/${config.resource}/${entityId(row)}`}
        >
          <ArrowUpRight size={13} aria-hidden="true" />
        </Link>
      </Button>
      {(canEdit || canDelete) && (
        <RowActionMenu label={`Thao tác với ${label}`}>
          {canEdit && (
            <RowActionDialogItem onSelect={onEdit}>
              <Pencil size={15} aria-hidden="true" /> Chỉnh sửa
            </RowActionDialogItem>
          )}
          {canDelete && (
            <RowActionDialogItem
              className="text-destructive"
              disabled={Boolean(deleteDisabledReason)}
              onSelect={onDelete}
            >
              <Trash2 size={15} aria-hidden="true" /> Xóa {config.singular}
            </RowActionDialogItem>
          )}
          {deleteDisabledReason && <DropdownMenu.Label>{deleteDisabledReason}</DropdownMenu.Label>}
        </RowActionMenu>
      )}
    </>
  );
}
