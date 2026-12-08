import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { AdminField } from "@/components/shared/AdminField";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { useToast } from "@/components/shared/toast/toast-context";
import { formatLocalDate } from "../../shared/format/format-value";
import { Input } from "@/components/ui/input";
import { apiClient } from "@/api/client";
import { useTransportAction } from "../../shared/hooks/useTransportAction";
import { ActionResult } from "../../shared/components/ActionResult";
import { useEntityList } from "../../shared/hooks/useEntityList";
import { useSchedules } from "../../shared/hooks/useSchedules";
import { stationsApi } from "../../stations/api";
import { routeStopsApi } from "../../route-stops/api";
import { itineraryIssues } from "../../route-stops/itinerary";
import type { TransportRoute } from "../types";

export function RouteOperations({ routeId }: { routeId: number }) {
  const [start, setStart] = useState("");
  const [check, setCheck] = useState(false);
  const [confirmCopy, setConfirmCopy] = useState(false);
  const toast = useToast();
  const nav = useNavigate(),
    trips = useSchedules(),
    stations = useEntityList(stationsApi),
    stops = useEntityList(routeStopsApi, { routeId });
  const pinned = trips.data?.some((t) => t.routeId === routeId);
  const copy = useTransportAction(async () => {
    const route = await apiClient<TransportRoute>("/routes/" + routeId + "/versions", {
      method: "POST",
      params: { effectiveFromAt: start },
    });
    toast.success("Đã tạo phiên bản tuyến.");
    nav("/admin/routes/" + route.id);
  });
  const problems = itineraryIssues(stops.data ?? [], stations.data ?? []);
  return (
    <section className="admin-panel space-y-3 p-4">
      {pinned && <p>Lộ trình đã khóa vì có chuyến sử dụng phiên bản này.</p>}
      <form
        className="space-y-2"
        onSubmit={(e) => {
          e.preventDefault();
          copy.reset();
          setConfirmCopy(true);
        }}
      >
        <div className="admin-field-row">
          <AdminField id="route-version-start" label="Phiên bản mới có hiệu lực từ" width="wide">
            <Input
              id="route-version-start"
              type="datetime-local"
              required
              value={start}
              onChange={(e) => setStart(e.target.value)}
            />
          </AdminField>
          <Button disabled={copy.isPending}>Tạo phiên bản từ tuyến này</Button>
        </div>
        <p>Phiên bản cũ kết thúc tại thời điểm này nếu còn hiệu lực.</p>
      </form>
      {confirmCopy && (
        <Dialog open onOpenChange={(open) => !open && !copy.isPending && setConfirmCopy(false)}>
          <DialogContent className="admin-portal">
            <DialogHeader>
              <DialogTitle>Tạo phiên bản tuyến?</DialogTitle>
              <DialogDescription>
                Phiên bản mới có hiệu lực từ {formatLocalDate(start)}. Phiên bản cũ kết thúc tại mốc này nếu còn hiệu
                lực.
              </DialogDescription>
            </DialogHeader>
            <ActionResult action={copy} />
            <DialogFooter>
              <Button variant="outline" disabled={copy.isPending} onClick={() => setConfirmCopy(false)}>
                Hủy
              </Button>
              <Button disabled={copy.isPending} onClick={() => copy.mutate()}>
                {copy.isPending ? "Đang tạo…" : "Xác nhận tạo phiên bản"}
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>
      )}
      <Button variant="outline" onClick={() => setCheck(true)}>
        Kiểm tra lộ trình
      </Button>{" "}
      <Link to={"/admin/route-stops?routeId=" + routeId}>Quản lý điểm dừng</Link>
      {check &&
        (stops.error || stations.error ? (
          <p role="alert">Chưa tải được lộ trình.</p>
        ) : stops.isPending || stations.isPending ? (
          <p>Đang tải…</p>
        ) : problems.length ? (
          <ul>
            {problems.map((msg) => (
              <li key={msg}>{msg}</li>
            ))}
          </ul>
        ) : (
          <p>Lộ trình hợp lệ.</p>
        ))}
    </section>
  );
}
