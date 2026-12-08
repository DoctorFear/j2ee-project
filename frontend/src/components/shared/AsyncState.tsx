import { AlertCircle, Inbox, LoaderCircle } from "lucide-react";
import { Button } from "@/components/ui/button";
export function LoadingState({ message = "Đang tải dữ liệu…" }: { message?: string }) {
  return (
    <div role="status" className="flex min-h-36 items-center justify-center gap-2 text-muted-foreground">
      <LoaderCircle aria-hidden="true" className="motion-safe:animate-spin" size={18} />
      {message}
    </div>
  );
}
export function ErrorState({ error, retry }: { error: Error | string; retry?: () => void }) {
  return (
    <div role="alert" className="flex min-h-36 flex-col items-center justify-center gap-3 p-6 text-center">
      <AlertCircle aria-hidden="true" className="text-destructive" size={25} />
      <p className="max-w-lg text-sm [overflow-wrap:anywhere]">{typeof error === "string" ? error : error.message}</p>
      {retry && (
        <Button variant="outline" onClick={retry}>
          Thử lại
        </Button>
      )}
    </div>
  );
}
export function EmptyState({
  message = "Chưa có dữ liệu",
  detail = "Thêm bản ghi mới hoặc thay đổi bộ lọc để bắt đầu.",
}: {
  message?: string;
  detail?: string;
}) {
  return (
    <div className="flex min-h-48 flex-col items-center justify-center gap-2 p-6 text-center">
      <Inbox aria-hidden="true" size={30} className="mb-2 text-muted-foreground" />
      <strong>{message}</strong>
      <p className="text-sm text-muted-foreground">{detail}</p>
    </div>
  );
}

export function TableLoadingState() {
  return (
    <div role="status" className="grid gap-4 border-t p-5">
      <span className="sr-only">Đang tải dữ liệu…</span>
      {[0, 1, 2, 3].map((row) => (
        <div key={row} aria-hidden="true" className="grid grid-cols-4 gap-4 motion-safe:animate-pulse">
          <span className="col-span-2 h-3 rounded-sm bg-muted" />
          <span className="h-3 rounded-sm bg-muted" />
          <span className="h-3 rounded-sm bg-muted" />
        </div>
      ))}
    </div>
  );
}
