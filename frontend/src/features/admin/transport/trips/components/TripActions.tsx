import { useState } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { Send, Clock, Ban, ShoppingCart } from "lucide-react";
import { AdminField } from "@/components/shared/AdminField";
import { useToast } from "@/components/shared/toast/toast-context";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogDescription } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { NativeSelect, NativeSelectOption } from "@/components/ui/native-select";
import { transportKeys } from "../../shared/queries/keys";
import { tripsApi } from "../api";
import type { Trip } from "../types";
import { enumLabels } from "../../shared/constants/enum-labels";
const transitions: Record<Trip["saleStatus"], Trip["saleStatus"][]> = {
  NOT_OPEN: ["OPEN", "CLOSED"],
  OPEN: ["PAUSED", "CLOSED"],
  PAUSED: ["OPEN", "CLOSED"],
  CLOSED: [],
};

export function TripActions({ trip }: { trip: Trip }) {
  const toast = useToast();
  const queryClient = useQueryClient();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [publishDialog, setPublishDialog] = useState(false);
  const [saleDialog, setSaleDialog] = useState(false);
  const [newSaleStatus, setNewSaleStatus] = useState<Trip["saleStatus"]>(trip.saleStatus);

  const [estimateDialog, setEstimateDialog] = useState(false);
  const [estDep, setEstDep] = useState(trip.estimatedDepartureAt ?? "");
  const [estArr, setEstArr] = useState(trip.estimatedArrivalAt ?? "");

  const [cancelDialog, setCancelDialog] = useState(false);
  const [cancelReason, setCancelReason] = useState("");

  const refresh = () => queryClient.invalidateQueries({ queryKey: transportKeys.all });

  const handlePublish = async () => {
    setBusy(true);
    setError(null);
    try {
      await tripsApi.publish(trip.id);
      setPublishDialog(false);
      toast.success("Đã phát hành chuyến.");
      await refresh();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Không thể phát hành chuyến xe.");
    } finally {
      setBusy(false);
    }
  };

  const handleSaveSaleStatus = async () => {
    setBusy(true);
    setError(null);
    try {
      await tripsApi.changeSaleStatus(trip.id, newSaleStatus);
      setSaleDialog(false);
      toast.success("Đã cập nhật trạng thái bán vé.");
      await refresh();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Không thể đổi trạng thái bán vé");
    } finally {
      setBusy(false);
    }
  };

  const handleSaveEstimate = async () => {
    setBusy(true);
    setError(null);
    try {
      await tripsApi.changeEstimate(trip.id, estDep || null, estArr || null);
      setEstimateDialog(false);
      toast.success("Đã cập nhật giờ ước tính.");
      await refresh();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Không thể cập nhật giờ ước tính");
    } finally {
      setBusy(false);
    }
  };

  const handleCancelTrip = async () => {
    if (!cancelReason.trim()) {
      setError("Vui lòng nhập lý do hủy chuyến");
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await tripsApi.cancel(trip.id, cancelReason.trim());
      setCancelDialog(false);
      toast.success("Đã hủy chuyến.");
      await refresh();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Không thể hủy chuyến xe");
    } finally {
      setBusy(false);
    }
  };

  const isClosedOrCancelled = trip.status === "COMPLETED" || trip.status === "CANCELLED";
  const choices = transitions[trip.saleStatus];
  const canCancel = (trip.status === "DRAFT" || trip.status === "SCHEDULED") && trip.bookedSeats === 0;

  return (
    <>
      <div className="flex flex-wrap items-center gap-2">
        {trip.status === "DRAFT" && (
          <Button
            variant="default"
            size="sm"
            disabled={busy}
            onClick={() => {
              setError(null);
              setPublishDialog(true);
            }}
          >
            <Send size={14} className="mr-1.5" />
            Phát hành chuyến
          </Button>
        )}

        {!isClosedOrCancelled && (
          <>
            {trip.status === "SCHEDULED" && choices.length > 0 && (
              <Button
                variant="outline"
                size="sm"
                disabled={busy}
                onClick={() => {
                  setNewSaleStatus(choices[0]);
                  setError(null);
                  setSaleDialog(true);
                }}
              >
                <ShoppingCart size={14} className="mr-1.5" />
                {trip.saleStatus === "PAUSED" ? "Mở lại hoặc đóng bán" : "Đổi trạng thái bán"}
              </Button>
            )}

            {trip.status !== "DRAFT" && (
              <Button
                variant="outline"
                size="sm"
                disabled={busy}
                onClick={() => {
                  setEstDep(trip.estimatedDepartureAt ?? "");
                  setEstArr(trip.estimatedArrivalAt ?? "");
                  setError(null);
                  setEstimateDialog(true);
                }}
              >
                <Clock size={14} className="mr-1.5" />
                Cập nhật giờ ước tính
              </Button>
            )}

            {["DRAFT", "SCHEDULED"].includes(trip.status) && trip.bookedSeats !== 0 && (
              <p>
                {trip.bookedSeats == null ? (
                  <>
                    Chưa xác minh được số ghế.{" "}
                    <Button variant="outline" onClick={refresh}>
                      Thử lại
                    </Button>
                  </>
                ) : (
                  "Chuyến đã có vé, không thể hủy."
                )}
              </p>
            )}
            {canCancel && (
              <Button
                variant="outline"
                size="sm"
                className="text-destructive hover:bg-destructive/10"
                disabled={busy}
                onClick={() => {
                  setCancelReason("");
                  setError(null);
                  setCancelDialog(true);
                }}
              >
                <Ban size={14} className="mr-1.5" />
                Hủy chuyến
              </Button>
            )}
          </>
        )}
      </div>

      {publishDialog && (
        <Dialog open onOpenChange={(open) => !open && !busy && setPublishDialog(false)}>
          <DialogContent className="admin-portal">
            <DialogHeader>
              <DialogTitle>Phát hành chuyến xe?</DialogTitle>
              <DialogDescription>Chuyến {trip.code} sẽ được công bố để điều hành.</DialogDescription>
            </DialogHeader>
            {error && (
              <p role="alert" className="text-sm text-destructive">
                {error}
              </p>
            )}
            <div className="flex justify-end gap-2">
              <Button variant="outline" disabled={busy} onClick={() => setPublishDialog(false)}>
                Hủy
              </Button>
              <Button disabled={busy} onClick={handlePublish}>
                {busy ? "Đang phát hành…" : "Xác nhận phát hành"}
              </Button>
            </div>
          </DialogContent>
        </Dialog>
      )}

      {saleDialog && (
        <Dialog open onOpenChange={(open) => !open && !busy && setSaleDialog(false)}>
          <DialogContent className="admin-portal">
            <DialogHeader>
              <DialogTitle>Trạng thái mở bán vé</DialogTitle>
              <DialogDescription>
                Điều chỉnh trạng thái mở bán vé cho chuyến #{trip.id} ({trip.code}).
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-4 py-2">
              <AdminField id="trip-sale-status" label="Trạng thái bán vé">
                <NativeSelect
                  id="trip-sale-status"
                  value={newSaleStatus}
                  onChange={(e) => setNewSaleStatus(e.target.value as Trip["saleStatus"])}
                >
                  {choices.map((value) => (
                    <NativeSelectOption key={value} value={value}>
                      {enumLabels[value]}
                    </NativeSelectOption>
                  ))}
                </NativeSelect>
              </AdminField>
              {error && (
                <p role="alert" className="text-sm text-destructive">
                  {error}
                </p>
              )}
            </div>
            <div className="flex justify-end gap-2">
              <Button variant="outline" disabled={busy} onClick={() => setSaleDialog(false)}>
                Hủy
              </Button>
              <Button disabled={busy} onClick={handleSaveSaleStatus}>
                {busy ? "Đang lưu…" : "Cập nhật"}
              </Button>
            </div>
          </DialogContent>
        </Dialog>
      )}

      {/* Dialog Cập nhật giờ ước tính */}
      {estimateDialog && (
        <Dialog open onOpenChange={(open) => !open && !busy && setEstimateDialog(false)}>
          <DialogContent className="admin-portal">
            <DialogHeader>
              <DialogTitle>Cập nhật giờ ước tính</DialogTitle>
              <DialogDescription>
                Cập nhật giờ khởi hành hoặc giờ đến dự kiến khi chuyến có thay đổi lịch trình.
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-4 py-2">
              <div className="admin-field-row">
                <AdminField id="trip-estimated-departure" label="Giờ khởi hành ước tính" width="datetime">
                  <Input
                    id="trip-estimated-departure"
                    type="datetime-local"
                    step="1"
                    value={estDep}
                    onChange={(e) => setEstDep(e.target.value)}
                  />
                </AdminField>
                <AdminField id="trip-estimated-arrival" label="Giờ đến ước tính" width="datetime">
                  <Input
                    id="trip-estimated-arrival"
                    type="datetime-local"
                    step="1"
                    value={estArr}
                    onChange={(e) => setEstArr(e.target.value)}
                  />
                </AdminField>
              </div>
              {error && (
                <p role="alert" className="text-sm text-destructive">
                  {error}
                </p>
              )}
            </div>
            <div className="flex justify-end gap-2">
              <Button variant="outline" disabled={busy} onClick={() => setEstimateDialog(false)}>
                Hủy
              </Button>
              <Button disabled={busy} onClick={handleSaveEstimate}>
                {busy ? "Đang lưu…" : "Lưu thay đổi"}
              </Button>
            </div>
          </DialogContent>
        </Dialog>
      )}

      {/* Dialog Hủy chuyến */}
      {cancelDialog && (
        <Dialog open onOpenChange={(open) => !open && !busy && setCancelDialog(false)}>
          <DialogContent className="admin-portal">
            <DialogHeader>
              <DialogTitle>Xác nhận hủy chuyến xe</DialogTitle>
              <DialogDescription>
                Chuyến xe #{trip.id} ({trip.code}) sẽ chuyển sang trạng thái Đã hủy. Thao tác này không thể hoàn tác.
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-4 py-2">
              <AdminField
                id="trip-cancel-reason"
                label={
                  <>
                    Lý do hủy chuyến <span className="text-destructive">*</span>
                  </>
                }
              >
                <Input
                  id="trip-cancel-reason"
                  placeholder="Nhập lý do hủy chuyến (thời tiết, sự cố kỹ thuật,...)"
                  value={cancelReason}
                  onChange={(e) => setCancelReason(e.target.value)}
                  aria-required="true"
                  aria-invalid={Boolean(error && !cancelReason.trim())}
                  aria-describedby={error ? "trip-cancel-error" : undefined}
                />
              </AdminField>
              {error && (
                <p id="trip-cancel-error" role="alert" className="text-sm text-destructive">
                  {error}
                </p>
              )}
            </div>
            <div className="flex justify-end gap-2">
              <Button variant="outline" disabled={busy} onClick={() => setCancelDialog(false)}>
                Bỏ qua
              </Button>
              <Button variant="destructive" disabled={busy} onClick={handleCancelTrip}>
                {busy ? "Đang xử lý…" : "Xác nhận hủy chuyến"}
              </Button>
            </div>
          </DialogContent>
        </Dialog>
      )}
    </>
  );
}
