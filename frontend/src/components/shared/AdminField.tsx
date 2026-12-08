import type { ReactNode } from "react";
import { cn } from "@/lib/utils";

export function AdminField({
  id,
  label,
  width,
  className,
  children,
}: {
  id: string;
  label: ReactNode;
  width?: "search" | "wide" | "date" | "datetime";
  className?: string;
  children: ReactNode;
}) {
  return (
    <div className={cn("admin-field", className)} data-width={width}>
      <label className="admin-field-label" htmlFor={id}>
        {label}
      </label>
      {children}
    </div>
  );
}
