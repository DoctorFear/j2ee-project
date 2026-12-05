import type { ModuleConfig } from "../types/module-config";
import type { TransportEntity } from "../types/resource";
import { entityId } from "../model/entity-id";
import { useEntityForm } from "../hooks/useEntityForm";
import { EntityForm } from "./EntityForm";
import { EntityOptions } from "./EntityOptions";

export function EntityFormController({
  config,
  entity,
  onSaved,
  onCancel,
  setBusy,
}: {
  config: ModuleConfig;
  entity?: TransportEntity;
  onSaved: () => void;
  onCancel: () => void;
  setBusy: (busy: boolean) => void;
}) {
  const form = useEntityForm({ config, entity, onSaved, setBusy });
  const { CreateFormExtension, RelationOptions } = config;
  const currentId = entity ? Number(entityId(entity)) || undefined : undefined;
  return (
    <>
      {CreateFormExtension && (
        <CreateFormExtension
          entity={entity}
          control={form.control}
          getValues={form.getValues}
          setValue={form.setValue}
        />
      )}
      <EntityForm
        form={form}
        note={config.note}
        onCancel={onCancel}
        renderRelationOptions={(api) =>
          RelationOptions ? (
            <RelationOptions api={api} control={form.control} />
          ) : (
            <EntityOptions api={api} config={config} formControl={form.control} currentEntityId={currentId} />
          )
        }
      />
    </>
  );
}
