import { PrintManifest } from "../../shared/components/PrintManifest";
import { useQuery } from "@tanstack/react-query";
import { Armchair, RefreshCw } from "lucide-react";
import { DataTable } from "@/components/shared/DataTable";
import { ErrorState, LoadingState } from "@/components/shared/AsyncState";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { cn } from "@/lib/utils";
import { tripsApi } from "../api";
import type { TripManifest } from "../types";

const seatStatus = {
  sold: { label: "Đã đặt", style: "border-primary/30 bg-primary/10 text-primary" },
  held: { label: "Đang giữ", style: "border-amber-500/30 bg-amber-500/10 text-amber-800 dark:text-amber-300" },
  available: { label: "Còn trống", style: "border-border bg-background text-muted-foreground" },
};

function TripSeatMap({ seats, passengers, heldSeats }: TripManifest) {
  const sold = new Set(passengers.map((passenger) => passenger.seatCode));
  const held = new Set(heldSeats);
  const decks = [
    { id: "A", label: "Tầng dưới", seats: seats.filter((seat) => seat.deck === "A") },
    { id: "B", label: "Tầng trên", seats: seats.filter((seat) => seat.deck === "B") },
  ].filter((deck) => deck.seats.length > 0);

  return (
    <div className="space-y-3 px-5 pb-5">
      <h3 className="text-sm font-semibold">Sơ đồ ghế</h3>
      {decks.length === 0 ? (
        <p className="text-sm text-muted-foreground">Chưa có cấu hình sơ đồ ghế cho chuyến này.</p>
      ) : (
        <>
          <div className="flex flex-wrap gap-2">
            {Object.values(seatStatus).map(({ label, style }) => (
              <Badge key={label} variant="outline" className={style}>
                {label}
              </Badge>
            ))}
          </div>
          <div className="grid max-w-xl gap-3 sm:grid-cols-2">
            {decks.map((deck) => (
              <div key={deck.id} className="rounded-xl border bg-muted/30 p-3">
                <h4 className="mb-2 text-sm font-medium">{deck.label}</h4>
                <ul className="m-0 grid list-none grid-cols-3 gap-2 p-0" aria-label={deck.label}>
                  {deck.seats.map(({ code, row }) => {
                    const status = sold.has(code)
                      ? seatStatus.sold
                      : held.has(code)
                        ? seatStatus.held
                        : seatStatus.available;
                    return (
                      <li
                        key={code}
                        title={`${code} · ${status.label}`}
                        style={{ gridRow: row }}
                        className={cn(
                          "flex items-center justify-center gap-1 rounded-md border px-1 py-2 text-xs",
                          status.style
                        )}
                      >
                        <Armchair size={14} aria-hidden="true" />
                        {code}
                        <span className="sr-only">, {status.label}</span>
                      </li>
                    );
                  })}
                </ul>
              </div>
            ))}
          </div>
        </>
      )}
    </div>
  );
}

export function TripManifestPanel({ tripId, code }: { tripId: number; code: string }) {
  const query = useQuery({
    queryKey: ["transport", "trips", "manifest", tripId],
    queryFn: ({ signal }) => tripsApi.manifest(tripId, signal),
    staleTime: 0,
    refetchOnMount: "always",
  });
  const refresh = () => void query.refetch();

  return (
    <section className="admin-panel mt-4">
      <div className="admin-panel-heading">
        <div>
          <h2>Hành khách và sơ đồ ghế</h2>
          {query.isSuccess && <p>{query.data.passengers.length} vé đã thanh toán</p>}
        </div>
        {query.data && <PrintManifest code={code} passengers={query.data.passengers} />}
        <Button variant="outline" size="sm" disabled={query.isFetching} onClick={refresh}>
          <RefreshCw size={14} className={query.isFetching ? "animate-spin" : ""} />
          Làm mới hành khách
        </Button>
      </div>
      {query.isPending ? (
        <LoadingState />
      ) : query.isError ? (
        <ErrorState error={query.error} retry={refresh} />
      ) : (
        <>
          <TripSeatMap {...query.data} />
          <div className="border-t">
            <h3 className="px-5 py-3 text-sm font-semibold">Danh sách hành khách</h3>
            {query.data.passengers.length > 0 ? (
              <DataTable
                rows={query.data.passengers}
                rowKey={(passenger) => passenger.ticketCode}
                caption="Hành khách có vé đã thanh toán"
                columns={[
                  { key: "seatCode", label: "Ghế", render: (passenger) => passenger.seatCode },
                  { key: "customerName", label: "Tên liên hệ", render: (passenger) => passenger.customerName },
                  {
                    key: "customerPhone",
                    label: "Số điện thoại",
                    render: (passenger) => passenger.customerPhone || "—",
                  },
                  { key: "ticketCode", label: "Mã vé", render: (passenger) => passenger.ticketCode },
                  {
                    key: "boarded",
                    label: "Lên xe",
                    render: (passenger) => (passenger.boarded ? "Đã lên xe" : "Chưa lên xe"),
                  },
                ]}
              />
            ) : (
              <p className="px-5 pb-4 text-sm text-muted-foreground">Chưa có hành khách thanh toán vé.</p>
            )}
          </div>
        </>
      )}
    </section>
  );
}
