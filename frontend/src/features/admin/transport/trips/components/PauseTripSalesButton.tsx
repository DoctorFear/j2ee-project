import { Pause, Play } from "lucide-react";
import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from "@/components/ui/dialog";
import { useToast } from "@/components/shared/toast/toast-context";
import { transportKeys } from "../../shared/queries/keys";
import { tripsApi } from "../api";
import type { Trip } from "../types";

export function PauseTripSalesButton({ trip }: { trip: Trip }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const [open, setOpen] = useState(false);
  const isPaused = trip.saleStatus === "PAUSED";
  const action = isPaused ? "Mở bán lại" : "Tạm dừng bán";
  const toggleSale = useMutation({
    mutationFn: () => tripsApi.changeSaleStatus(trip.id, isPaused ? "OPEN" : "PAUSED"),
    onSuccess: () => {
      setOpen(false);
      toast.success(isPaused ? "Đã mở bán lại." : "Đã tạm dừng bán vé.");
      return queryClient.invalidateQueries({ queryKey: transportKeys.all });
    },
  });

  if (trip.status !== "SCHEDULED" || (trip.saleStatus !== "OPEN" && trip.saleStatus !== "PAUSED")) return null;

  return (
    <Dialog
      open={open}
      onOpenChange={(next) => {
        if (toggleSale.isPending) return;
        toggleSale.reset();
        setOpen(next);
      }}
    >
      <DialogTrigger asChild>
        <Button variant="outline" size="icon-sm" title={action} aria-label={action}>
          {isPaused ? <Play size={14} aria-hidden="true" /> : <Pause size={14} aria-hidden="true" />}
        </Button>
      </DialogTrigger>
      <DialogContent className="admin-portal">
        <DialogHeader>
          <DialogTitle>{action} vé?</DialogTitle>
          <DialogDescription>
            Xác nhận {action.toLocaleLowerCase("vi-VN")} vé cho chuyến {trip.code}.
          </DialogDescription>
        </DialogHeader>
        {toggleSale.error && (
          <p role="alert" className="text-sm text-destructive">
            {toggleSale.error.message}
          </p>
        )}
        <DialogFooter>
          <Button variant="outline" disabled={toggleSale.isPending} onClick={() => setOpen(false)}>
            Hủy
          </Button>
          <Button disabled={toggleSale.isPending} onClick={() => toggleSale.mutate()}>
            {toggleSale.isPending ? "Đang cập nhật…" : "Xác nhận"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
