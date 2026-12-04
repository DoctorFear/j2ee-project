export function ActionResult({ action }: { action: { error: Error | null; isSuccess: boolean } }) {
  if (action.error)
    return (
      <p role="alert" className="text-destructive">
        {action.error.message}
      </p>
    );
  return action.isSuccess ? <p role="status">Đã lưu thay đổi.</p> : null;
}
