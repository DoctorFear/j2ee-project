import { useSearchParams } from "react-router-dom";
import { Input } from "@/components/ui/input";
import { NativeSelect } from "@/components/ui/native-select";
import { routesApi } from "../../routes/api";
import { EntityOptions } from "../../shared/components/EntityOptions";

export function TripStatisticFilters() {
  const [params, setParams] = useSearchParams();
  const change = (key: string, value: string) => {
    const next = new URLSearchParams(params);
    if (value) next.set(key, value);
    else next.delete(key);
    next.delete("page");
    setParams(next, { replace: true });
  };

  return (
    <>
      <label className="flex items-center gap-2 text-sm">
        Tuyến
        <NativeSelect value={params.get("routeId") ?? ""} onChange={(event) => change("routeId", event.target.value)}>
          <option value="">Tất cả tuyến</option>
          <EntityOptions api={routesApi} />
        </NativeSelect>
      </label>
      <label className="flex items-center gap-2 text-sm">
        Khởi hành từ
        <Input
          type="date"
          value={params.get("fromDate") ?? ""}
          onChange={(event) => change("fromDate", event.target.value)}
        />
      </label>
      <label className="flex items-center gap-2 text-sm">
        Đến ngày
        <Input
          type="date"
          value={params.get("toDate") ?? ""}
          onChange={(event) => change("toDate", event.target.value)}
        />
      </label>
    </>
  );
}
