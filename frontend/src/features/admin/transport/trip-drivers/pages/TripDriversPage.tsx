import { EntityListPage } from "../../shared/pages/EntityListPage";
import { ListFilter } from "../../shared/components/ListFilter";
import { EntityOptions } from "../../shared/components/EntityOptions";
import { driversApi } from "../../drivers/api";
import { tripsApi } from "../../trips/api";
import { tripDriversModule } from "../module";
export default function TripDriversPage() {
  return (
    <EntityListPage
      config={tripDriversModule}
      filters={
        <>
          <ListFilter name="driverId" label="Tài xế">
            <EntityOptions api={driversApi} />
          </ListFilter>
          <ListFilter name="tripId" label="Chuyến">
            <EntityOptions api={tripsApi} />
          </ListFilter>
        </>
      }
    />
  );
}
