import { createContext, useContext, useRef, type ComponentProps, type ReactNode } from "react";
import { Ellipsis } from "lucide-react";
import { DropdownMenu } from "radix-ui";
import { Button } from "@/components/ui/button";

const MenuDialogContext = createContext((action: () => void) => action());

export function RowActionDialogItem({
  onSelect,
  ...props
}: Omit<ComponentProps<typeof DropdownMenu.Item>, "onSelect"> & { onSelect: () => void }) {
  const queueDialog = useContext(MenuDialogContext);
  return <DropdownMenu.Item {...props} onSelect={() => queueDialog(onSelect)} />;
}

export function RowActionMenu({ label, children }: { label: string; children: ReactNode }) {
  const trigger = useRef<HTMLButtonElement>(null);
  const pendingAction = useRef<(() => void) | null>(null);

  return (
    <DropdownMenu.Root modal={false}>
      <DropdownMenu.Trigger asChild>
        <Button ref={trigger} size="icon-sm" variant="ghost" aria-label={label} title={label}>
          <Ellipsis size={18} aria-hidden="true" />
        </Button>
      </DropdownMenu.Trigger>
      <DropdownMenu.Portal>
        <DropdownMenu.Content
          align="end"
          sideOffset={5}
          className="admin-portal admin-action-menu"
          onCloseAutoFocus={(event) => {
            const action = pendingAction.current;
            if (!action) return;
            pendingAction.current = null;
            event.preventDefault();
            trigger.current?.focus({ preventScroll: true });
            action();
          }}
        >
          <MenuDialogContext.Provider value={(action) => (pendingAction.current = action)}>
            {children}
          </MenuDialogContext.Provider>
        </DropdownMenu.Content>
      </DropdownMenu.Portal>
    </DropdownMenu.Root>
  );
}
