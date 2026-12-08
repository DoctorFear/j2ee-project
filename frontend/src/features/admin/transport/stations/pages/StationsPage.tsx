import { ListFilter } from "../../shared/components/ListFilter";
import { enumLabels } from "../../shared/constants/enum-labels";
import { EntityListPage } from "../../shared/pages/EntityListPage";
import { stationsModule, stationsTypes } from "../module";

export default function StationsPage() {
  return (
    <EntityListPage
      config={stationsModule}
      filters={
        <ListFilter name="type" label="Loại trạm">
          {stationsTypes.map((type) => (
            <option key={type} value={type}>
              {enumLabels[type]}
            </option>
          ))}
        </ListFilter>
      }
    />
  );
}
