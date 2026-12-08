import { ListFilter } from "../../shared/components/ListFilter";
import { enumLabels } from "../../shared/constants/enum-labels";
import { EntityListPage } from "../../shared/pages/EntityListPage";
import { vehiclesModule, vehiclesTypes } from "../module";

export default function VehiclesPage() {
  return (
    <EntityListPage
      config={vehiclesModule}
      filters={
        <ListFilter name="type" label="Loại xe">
          {vehiclesTypes.map((type) => (
            <option key={type} value={type}>
              {enumLabels[type]}
            </option>
          ))}
        </ListFilter>
      }
    />
  );
}
