import { EntityDetailPage } from "../shared/pages/EntityDetailPage";
import { segmentsModule } from "./module";
export default function SegmentDetailPage() {
  return <EntityDetailPage config={segmentsModule} />;
}
