import { useSearchParams } from "react-router-dom";

export function useRouteStopFilter() {
  const [params, setParams] = useSearchParams();
  const change = (updates: Record<string, string>) => {
    setParams(
      (current) => {
        const next = new URLSearchParams(current);
        for (const [key, value] of Object.entries(updates)) {
          if (value) next.set(key, value);
          else next.delete(key);
        }
        return next;
      },
      { replace: true }
    );
  };

  return {
    q: params.get("q") ?? "",
    selectedId: params.get("selected"),
    status: params.get("status") ?? "",
    routeId: params.get("routeId") ?? "",
    change,
  };
}
