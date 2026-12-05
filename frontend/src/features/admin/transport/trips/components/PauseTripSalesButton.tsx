import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@/components/ui/button";
import { transportKeys } from "../../shared/queries/keys";
import { tripsApi } from "../api";
import type { Trip } from "../types";

export function PauseTripSalesButton({ trip }: { trip: Trip }) {
  const queryClient = useQueryClient();
  const isPaused = trip.saleStatus === "PAUSED";
  const nextStatus = isPaused ? "OPEN" : "PAUSED";
  const toggleSale = useMutation({
    mutationFn: () => tripsApi.changeSaleStatus(trip.id, nextStatus),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: transportKeys.all });
    },
  });

  if (trip.status !== "SCHEDULED" || (trip.saleStatus !== "OPEN" && trip.saleStatus !== "PAUSED")) {
    return null;
  }

  return (
    <>
      <Button variant="outline" size="sm" disabled={toggleSale.isPending} onClick={() => toggleSale.mutate()}>
        {toggleSale.isPending
          ? isPaused
            ? "Đang mở bán…"
            : "Đang tạm dừng…"
          : isPaused
            ? "Mở bán lại"
            : "Tạm dừng bán"}
      </Button>
      {toggleSale.error && (
        <span role="alert" className="text-xs text-destructive">
          {toggleSale.error.message}
        </span>
      )}
    </>
  );
}
