import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { apiClient } from "@/api/client";
import { AdminField } from "@/components/shared/AdminField";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useTransportAction } from "../../shared/hooks/useTransportAction";
import { ActionResult } from "../../shared/components/ActionResult";
import { formatLocalDate } from "../../shared/format/format-value";
import { EntityDetailPage } from "../../shared/pages/EntityDetailPage";
import { ResourceSchedule } from "../../dispatch/ResourceSchedule";
import { stationsModule } from "../module";

function Addresses({ id }: { id: number }) {
  const [address, setAddress] = useState(""),
    [at, setAt] = useState("");
  const path = "/stations/" + id + "/addresses";
  const history = useQuery({
    queryKey: ["transport", "addresses", id],
    queryFn: ({ signal }) => apiClient<{ id: number; address: string; effectiveFromAt: string }[]>(path, { signal }),
  });
  const save = useTransportAction(async () => {
    await apiClient(path, { method: "POST", data: { address: address.trim(), effectiveFromAt: at } });
    setAddress("");
    setAt("");
  });
  return (
    <section className="admin-panel space-y-3 p-4">
      <h2>Lịch sử địa chỉ</h2>
      {history.error ? (
        <p role="alert">{history.error.message}</p>
      ) : (
        history.data?.map((row) => (
          <p key={row.id}>
            {formatLocalDate(row.effectiveFromAt)} · {row.address}
          </p>
        ))
      )}
      <form
        className="admin-field-row"
        onSubmit={(e) => {
          e.preventDefault();
          save.mutate();
        }}
      >
        <AdminField id="station-new-address" label="Địa chỉ mới" width="wide">
          <Input
            id="station-new-address"
            required
            maxLength={255}
            value={address}
            onChange={(e) => setAddress(e.target.value)}
          />
        </AdminField>
        <AdminField id="station-address-start" label="Hiệu lực từ" width="datetime">
          <Input
            id="station-address-start"
            type="datetime-local"
            required
            value={at}
            onChange={(e) => setAt(e.target.value)}
          />
        </AdminField>
        <Button disabled={save.isPending || !address.trim()}>Lưu địa chỉ</Button>
      </form>
      <ActionResult action={save} />
    </section>
  );
}
export default function StationDetailPage() {
  return (
    <EntityDetailPage config={stationsModule}>
      {(id) => (
        <>
          <Addresses key={id} id={id} />
          <ResourceSchedule resource="stations" id={id} upcoming />
        </>
      )}
    </EntityDetailPage>
  );
}
