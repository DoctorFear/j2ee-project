import { useId, type ReactNode } from "react";
import { useSearchParams } from "react-router-dom";
import { AdminField } from "@/components/shared/AdminField";
import { Input } from "@/components/ui/input";
import { NativeSelect } from "@/components/ui/native-select";

export function ListFilter({
  name,
  label,
  emptyLabel = "Tất cả",
  children,
}: {
  name: string;
  label: string;
  emptyLabel?: string;
  children?: ReactNode;
}) {
  const id = useId();
  const [params, setParams] = useSearchParams();
  const value = params.get(name) ?? "";
  const change = (v: string) => {
    const next = new URLSearchParams(params);
    next.delete("page");
    if (v) next.set(name, v);
    else next.delete(name);
    setParams(next, { replace: true });
  };
  return (
    <AdminField id={id} label={label} width={name === "routeId" ? "wide" : children ? undefined : "date"}>
      {children ? (
        <NativeSelect id={id} value={value} onChange={(e) => change(e.target.value)}>
          <option value="">{emptyLabel}</option>
          {children}
        </NativeSelect>
      ) : (
        <Input id={id} type="date" value={value} onChange={(e) => change(e.target.value)} />
      )}
    </AdminField>
  );
}
