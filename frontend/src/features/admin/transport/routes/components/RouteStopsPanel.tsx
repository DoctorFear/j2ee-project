import { RouteOperations } from "./RouteOperations";
import { RelatedRecords } from "../../shared/components/RelatedRecords";
import { routeStopsModule } from "../../route-stops/module";
export function RouteStopsPanel({ routeId }: { routeId: number }) {
  return (
    <>
      <RouteOperations key={routeId} routeId={routeId} />
      <RelatedRecords config={routeStopsModule} routeId={routeId} manageTo={"/admin/route-stops?routeId=" + routeId} />
    </>
  );
}
