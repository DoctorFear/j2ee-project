import * as React from "react";
import { cn } from "@/lib/utils";

function Input({ className, type, ...props }: React.ComponentProps<"input">) {
  return (
    <input
      type={type}
      data-slot="input"
      className={cn("selection:bg-primary selection:text-primary-foreground", className)}
      {...props}
    />
  );
}

export { Input };
