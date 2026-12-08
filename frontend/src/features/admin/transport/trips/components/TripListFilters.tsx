import { ListFilter } from "../../shared/components/ListFilter";
import { EntityOptions } from "../../shared/components/EntityOptions";
import { routesApi } from "../../routes/api";
import { enumLabels } from "../../shared/constants/enum-labels";
export function TripListFilters() {
  return (
    <>
      <ListFilter name="routeId" label="Tuyến vận tải" emptyLabel="Tất cả tuyến">
        <EntityOptions api={routesApi} />
      </ListFilter>
      <ListFilter name="departureDate" label="Ngày chạy" />
      <ListFilter name="saleStatus" label="Trạng thái bán">
        {["NOT_OPEN", "OPEN", "PAUSED", "CLOSED"].map((s) => (
          <option key={s} value={s}>
            {enumLabels[s]}
          </option>
        ))}
      </ListFilter>
    </>
  );
}
