import type { z } from "zod";
import type { ComponentType } from "react";
import type { UseFormReturn } from "react-hook-form";
import type { EntityApi } from "./entity-api";
import type { FieldConfig } from "./field-config";
import type { FormValues } from "./form";
import type { Resource, TransportEntity } from "./resource";

export type CreateFormExtensionProps = Pick<UseFormReturn<FormValues>, "control" | "getValues" | "setValue"> & {
  entity?: TransportEntity;
};

export interface ModuleConfig<K extends Resource = Resource> {
  resource: K;
  api: EntityApi<K>;
  RelationOptions?: ComponentType<{
    api: EntityApi;
    control: UseFormReturn<FormValues>["control"];
    entity?: TransportEntity;
  }>;
  Editor?: ComponentType<{ entity?: TransportEntity; onSaved: () => void; setBusy: (value: boolean) => void }>;
  defaultSort?: string;
  filterByRoute?: boolean;
  filterByDepartureDate?: boolean;
  CreateFormExtension?: ComponentType<CreateFormExtensionProps>;
  updateFields?: FieldConfig[];
  title: string;
  singular: string;
  description: string;
  columns: string[];
  fields: FieldConfig[];
  schema: z.ZodType<FormValues>;
  updateSchema?: z.ZodType<FormValues>;
  defaults: FormValues;
  canEdit?: (row: TransportEntity) => boolean;
  canDelete?: boolean | ((row: TransportEntity) => boolean);
  deleteDisabledReason?: (row: TransportEntity) => string | undefined;
  statusOptions?: string[];
  note?: string;
}
