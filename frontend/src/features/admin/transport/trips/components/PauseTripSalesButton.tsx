import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@/components/ui/button";
import { transportKeys } from "../../shared/queries/keys";
import { tripsApi } from "../api";
import type { Trip } from "../types";

export function PauseTripSalesButton({ trip }: { trip: Trip }) {
  const queryClient = useQueryClient();
  const pause = useMutation({
    mutationFn: () => tripsApi.changeSaleStatus(trip.id, "PAUSED"),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: transportKeys.all });
    },
  });

  if (trip.status !== "SCHEDULED" || trip.saleStatus !== "OPEN") return null;

  return (
    <>
      <Button variant="outline" size="sm" disabled={pause.isPending} onClick={() => pause.mutate()}>
        {pause.isPending ? "Đang tạm dừng…" : "Tạm dừng bán"}
      </Button>
      {pause.error && (
        <span role="alert" className="text-xs text-destructive">
          {pause.error.message}
        </span>
      )}
    </>
  );
}
