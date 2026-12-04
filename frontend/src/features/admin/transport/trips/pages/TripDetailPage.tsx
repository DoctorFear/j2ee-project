import { EntityDetailPage } from "../../shared/pages/EntityDetailPage";
import { tripsModule } from "../module";
import { TripRelatedRecords } from "../components/TripRelatedRecords";
import { DispatchPanel } from "../components/DispatchPanel";
import { TripActions } from "../components/TripActions";
import type { Trip } from "../types";

export default function TripDetailPage() {
  return (
    <EntityDetailPage config={tripsModule} extraActions={(entity) => <TripActions trip={entity as Trip} />}>
      {(id, entity) => (
        <>
          <DispatchPanel key={id} trip={entity as Trip} />
          <TripRelatedRecords code={(entity as Trip).code} tripId={id} />
        </>
      )}
    </EntityDetailPage>
  );
}
