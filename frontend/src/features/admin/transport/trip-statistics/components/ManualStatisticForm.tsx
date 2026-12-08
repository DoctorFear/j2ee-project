import { useState } from "react";
import { apiClient } from "@/api/client";
import { AdminField } from "@/components/shared/AdminField";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { NativeSelect } from "@/components/ui/native-select";
import { useSchedules } from "../../shared/hooks/useSchedules";
import { entityLabelWithId } from "../../shared/model/entity-label";
import { useTransportAction } from "../../shared/hooks/useTransportAction";
import { useEntityList } from "../../shared/hooks/useEntityList";
import { tripStatisticsApi } from "../api";
import type { TransportEntity } from "../../shared/types/resource";
import { statisticSchema } from "../schema";
export function ManualStatisticForm({
  entity,
  onSaved,
  setBusy,
}: {
  entity?: TransportEntity;
  onSaved: () => void;
  setBusy: (busy: boolean) => void;
}) {
  const record = entity && "revisionToken" in entity ? entity : undefined;
  const trips = useSchedules(),
    stats = useEntityList(tripStatisticsApi);
  const [id, setId] = useState(String(record?.tripId ?? ""));
  const [count, setCount] = useState(String(record?.validTicketCount ?? 0)),
    [gross, setGross] = useState(String(record?.collectedAmount ?? 0)),
    [refund, setRefund] = useState(String(record?.refundedAmount ?? 0));
  const [initialRevision] = useState(record?.revisionToken ?? "0");
  const trip = trips.data?.find((t) => t.id === Number(id));
  const save = useTransportAction(async () => {
    const parsed = statisticSchema.parse({
      tripId: Number(id),
      validTicketCount: Number(count),
      collectedAmount: Number(gross),
      refundedAmount: Number(refund),
    });
    await apiClient("/trip-statistics/" + parsed.tripId + "/manual", {
      method: "PUT",
      data: { ...parsed, expectedRevision: initialRevision },
    });
  });
  return (
    <form
      className="grid gap-4"
      onSubmit={async (e) => {
        e.preventDefault();
        setBusy(true);
        try {
          await save.mutateAsync();
          onSaved();
        } catch {
          /* The mutation exposes its error below the fields. */
        } finally {
          setBusy(false);
        }
      }}
    >
      <AdminField id="statistic-trip" label="Chuyến">
        <NativeSelect
          id="statistic-trip"
          required
          disabled={!!record}
          value={id}
          onChange={(e) => setId(e.target.value)}
        >
          <option value="">Chọn chuyến đã công bố</option>
          {trips.data
            ?.filter((t) => t.publishedAt && (t.id === record?.tripId || !stats.data?.some((s) => s.tripId === t.id)))
            .map((t) => (
              <option key={t.id} value={t.id}>
                {entityLabelWithId(t)}
              </option>
            ))}
        </NativeSelect>
      </AdminField>
      <div className="admin-field-row">
        <AdminField id="statistic-ticket-count" label="Số vé hợp lệ">
          <Input
            id="statistic-ticket-count"
            type="number"
            required
            min={0}
            max={trip?.capacitySnapshot ?? 0}
            value={count}
            onChange={(e) => setCount(e.target.value)}
          />
        </AdminField>
        <AdminField id="statistic-collected" label="Tiền thu">
          <Input
            id="statistic-collected"
            type="number"
            required
            min={0}
            max={999999999999999}
            value={gross}
            onChange={(e) => setGross(e.target.value)}
          />
        </AdminField>
        <AdminField id="statistic-refunded" label="Tiền hoàn">
          <Input
            id="statistic-refunded"
            type="number"
            required
            min={0}
            max={Number(gross)}
            value={refund}
            onChange={(e) => setRefund(e.target.value)}
          />
        </AdminField>
      </div>
      {(save.error || trips.error || stats.error) && (
        <p role="alert">{(save.error || trips.error || stats.error)?.message}</p>
      )}
      <Button disabled={!trip || save.isPending || !stats.isSuccess}>Lưu thống kê</Button>
    </form>
  );
}
