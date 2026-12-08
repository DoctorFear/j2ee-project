import { routesApi } from "../../routes/api";
import { EntityOptions } from "../../shared/components/EntityOptions";
import { ListFilter } from "../../shared/components/ListFilter";

export function TripStatisticFilters() {
  return (
    <>
      <ListFilter name="routeId" label="Tuyến vận tải" emptyLabel="Tất cả tuyến">
        <EntityOptions api={routesApi} />
      </ListFilter>
      <ListFilter name="fromDate" label="Khởi hành từ" />
      <ListFilter name="toDate" label="Đến ngày" />
    </>
  );
}
