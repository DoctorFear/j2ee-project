import { EntityListPage } from "../../shared/pages/EntityListPage";
import { ListFilter } from "../../shared/components/ListFilter";
import { driversModule } from "../module";
export default function DriversPage() {
  return (
    <EntityListPage
      config={driversModule}
      filters={
        <ListFilter label="Hạn GPLX" name="expiry">
          <option value="expired">Đã hết hạn</option>
          <option value="soon">Hết hạn trong 30 ngày</option>
          <option value="unknown">Chưa có ngày hết hạn</option>
        </ListFilter>
      }
    />
  );
}
