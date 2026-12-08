import { useSearchParams } from "react-router-dom";
import type { ReactNode } from "react";
export function ListFilter({ name, label, children }: { name: string; label: string; children?: ReactNode }) {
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
    <label className="flex min-w-0 max-w-full flex-wrap items-center gap-1.5">
      <span>{label}</span>
      {children ? (
        <select className="min-w-0 max-w-full" value={value} onChange={(e) => change(e.target.value)}>
          <option value="">Tất cả</option>
          {children}
        </select>
      ) : (
        <input className="min-w-0 max-w-full" type="date" value={value} onChange={(e) => change(e.target.value)} />
      )}
    </label>
  );
}
