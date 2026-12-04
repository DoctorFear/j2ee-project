import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { apiClient } from "@/api/client";
import { Button } from "@/components/ui/button";
import { useTransportAction } from "../../shared/hooks/useTransportAction";
import { ActionResult } from "../../shared/components/ActionResult";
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
    <section className="admin-panel admin-operation-fields p-4">
      <h2>Lịch sử địa chỉ</h2>
      {history.error ? (
        <p role="alert">{history.error.message}</p>
      ) : (
        history.data?.map((row) => (
          <p key={row.id}>
            {row.effectiveFromAt.replace("T", " ")} · {row.address}
          </p>
        ))
      )}
      <form
        className="flex flex-wrap gap-3 items-end"
        onSubmit={(e) => {
          e.preventDefault();
          save.mutate();
        }}
      >
        <label>
          Địa chỉ mới
          <input required maxLength={255} value={address} onChange={(e) => setAddress(e.target.value)} />
        </label>
        <label>
          Hiệu lực từ
          <input type="datetime-local" required value={at} onChange={(e) => setAt(e.target.value)} />
        </label>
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
