import { EntityListPage } from "../shared/pages/EntityListPage";
import { segmentsModule } from "./module";
export default function SegmentListPage() {
  return <EntityListPage config={segmentsModule} />;
}
