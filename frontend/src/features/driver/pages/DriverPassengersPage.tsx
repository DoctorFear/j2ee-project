// Màn hình 2: Danh sách đón/trả khách theo chuỗi trạm dừng (/driver/trips/:code/passengers)
import { useEffect, useState, useMemo, useRef } from "react";
import { useToast } from "@/components/shared/toast/toast-context";
import { Input } from "@/components/ui/input";
import { useParams, Link } from "react-router-dom";
import { ArrowLeft, Search, QrCode, RefreshCw, AlertCircle, Users, MapPin, RotateCcw } from "lucide-react";
import { Dialog, DialogContent, DialogTitle } from "@/components/ui/dialog";
import { DriverHeader } from "../components/DriverHeader";
import { PassengerCard } from "../components/PassengerCard";
import { driverApi } from "../api/driverApi";
import type { DriverPassenger, DriverTripSummary } from "../types/driver";

// Chuẩn hóa tiếng Việt không dấu để tìm kiếm linh hoạt
function normalizeVietnamese(text: string | undefined | null): string {
  if (!text) return "";
  return text
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/g, "d")
    .replace(/Đ/g, "D")
    .toLowerCase()
    .trim();
}

export default function DriverPassengersPage() {
  const { code: tripCode } = useParams<{ code: string }>();

  return tripCode ? <Passengers key={tripCode} tripCode={tripCode} /> : null;
}

function Passengers({ tripCode }: { tripCode: string }) {
  const toast = useToast();
  const [revision, setRevision] = useState(0);
  const [response, setResponse] = useState<{ revision: number; summary?: DriverTripSummary; error?: string }>();
  const summary = response?.revision === revision ? response.summary : undefined;
  const error = response?.revision === revision ? response.error : undefined;
  const loading = response?.revision !== revision;
  const [searchQuery, setSearchQuery] = useState("");
  const [activeTab, setActiveTab] = useState<"ALL" | "PICKUP" | "DROPOFF">("ALL");
  const [saving, setSaving] = useState(false);
  const [confirmUndoPassenger, setConfirmUndoPassenger] = useState<DriverPassenger | null>(null);
  const pending = useRef(false);
  const refresh = () => setRevision((value) => value + 1);

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    driverApi
      .getSummary(tripCode, signal)
      .then((summary) => {
        if (!signal.aborted) setResponse({ revision, summary });
      })
      .catch((error) => {
        if (!signal.aborted) {
          setResponse({
            revision,
            error: error instanceof Error ? error.message : "Không tải được danh sách hành khách.",
          });
        }
      });
    return () => controller.abort();
  }, [tripCode, revision]);

  async function executeToggle(ticketCode: string) {
    if (pending.current || loading) return;
    pending.current = true;
    setSaving(true);
    try {
      await driverApi.toggleBoarded(tripCode, ticketCode);
      setConfirmUndoPassenger(null);
      refresh();
    } catch (error) {
      toast.error(error instanceof Error ? error.message : "Không cập nhật được trạng thái hành khách.");
    } finally {
      pending.current = false;
      setSaving(false);
    }
  }

  function handleToggle(ticketCode: string) {
    if (pending.current || loading) return;
    const current = summary?.passengers.find((passenger) => passenger.ticketCode === ticketCode);
    if (!current) return;
    if (current.boarded) {
      setConfirmUndoPassenger(current);
      return;
    }
    void executeToggle(ticketCode);
  }

  // Lọc hành khách theo tab đang chọn và từ khóa không dấu tiếng Việt
  const filteredPassengers = useMemo(() => {
    if (!summary?.passengers) return [];
    const normalizedQuery = normalizeVietnamese(searchQuery);

    return summary.passengers.filter((p) => {
      if (activeTab === "PICKUP" && p.boarded) return false;
      if (activeTab === "DROPOFF" && !p.boarded) return false;

      if (!normalizedQuery) return true;

      const searchable = [
        p.customerName,
        p.seatCode,
        p.customerPhone,
        p.ticketCode,
        p.pickupStationName,
        p.dropOffStationName,
      ]
        .map(normalizeVietnamese)
        .join(" ");

      return searchable.includes(normalizedQuery);
    });
  }, [summary, searchQuery, activeTab]);

  // Gom nhóm hành khách theo trạm đón (hoặc trạm trả khi ở tab Điểm trả)
  const groupedByStation = useMemo(() => {
    const groups = new Map<string, { stationKey: string; stationLabel: string; passengers: DriverPassenger[] }>();
    const isDropOffMode = activeTab === "DROPOFF";

    for (const p of filteredPassengers) {
      const stationId = isDropOffMode ? p.dropOffStationId : p.pickupStationId;
      const stationName = isDropOffMode ? p.dropOffStationName : p.pickupStationName;
      const order = isDropOffMode ? p.dropOffStopOrder : p.pickupStopOrder;
      const stationKey = order == null ? stationId || stationName || "unknown" : String(order) + ":" + stationId;
      const stationLabel =
        stationName || (stationId ? `Trạm #${stationId}` : isDropOffMode ? "Điểm trả khách" : "Điểm đón khách");

      const existing = groups.get(stationKey);
      if (existing) {
        existing.passengers.push(p);
      } else {
        groups.set(stationKey, {
          stationKey,
          stationLabel: order == null ? stationLabel : stationLabel + " · Điểm " + order,
          passengers: [p],
        });
      }
    }

    return Array.from(groups.values());
  }, [filteredPassengers, activeTab]);

  return (
    <div className="min-h-screen bg-slate-200/70 flex justify-center font-sans antialiased">
      <div className="w-full max-w-[500px] min-h-screen bg-slate-50 flex flex-col pb-12 sm:shadow-xl sm:border-x sm:border-slate-200/80">
        {/* Header riêng tài xế */}
        <DriverHeader title="Danh sách đón/trả" subtitle={`Chuyến ${tripCode}`} />

        {/* Main Container */}
        <main className="w-full space-y-3.5 px-3.5 py-3.5">
        {/* Thanh công cụ: Nút quay lại & Nút chuyển sang Quét QR */}
        <div className="flex items-center justify-between">
          <Link
            to="/driver/trips"
            aria-label="Quay lại lịch ca trực"
            className="w-9 h-9 rounded-xl bg-white border border-slate-200 hover:bg-slate-100 flex items-center justify-center text-slate-700 transition-colors shadow-2xs text-decoration-none"
          >
            <ArrowLeft size={18} />
          </Link>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={refresh}
              disabled={saving || loading}
              className="w-9 h-9 rounded-xl bg-white border border-slate-200 hover:bg-slate-100 flex items-center justify-center text-slate-700 transition-colors shadow-2xs cursor-pointer"
              title="Làm mới danh sách"
            >
              <RefreshCw size={16} />
            </button>

            <Link
              to={`/driver/trips/${encodeURIComponent(tripCode || "")}/scan`}
              className="py-2 px-3 rounded-xl bg-emerald-700 hover:bg-emerald-800 text-white! font-extrabold text-xs flex items-center gap-1.5 transition-colors text-decoration-none shadow-xs"
            >
              <QrCode size={15} /> Quét vé QR
            </Link>
          </div>
        </div>

        {/* Thanh tiến độ lên xe */}
        <div className="bg-white rounded-2xl p-4 border border-slate-200 shadow-2xs space-y-2">
          <div className="flex items-center justify-between text-xs font-bold text-slate-600">
            <span>Tiến độ khách lên xe</span>
            <span className="text-emerald-700 font-black">
              {summary?.totalBoarded || 0}/{summary?.totalPassengers || 0} khách
            </span>
          </div>
          <div className="w-full bg-slate-100 rounded-full h-2.5 overflow-hidden">
            <div
              className="bg-emerald-700 h-2.5 rounded-full transition-all duration-300"
              style={{
                width: `${
                  summary?.totalPassengers
                    ? Math.round(((summary.totalBoarded || 0) / summary.totalPassengers) * 100)
                    : 0
                }%`,
              }}
            ></div>
          </div>
        </div>

        {/* Ô tìm kiếm hành khách (hỗ trợ không dấu tiếng Việt) */}
        <div className="relative">
          <Search
            size={16}
            aria-hidden="true"
            className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-500"
          />
          <Input
            type="text"
            aria-label="Tìm kiếm hành khách"
            placeholder="Tìm theo tên, ghế, SĐT, mã vé hoặc trạm (không dấu)..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="pl-9 [--ring:#047857]"
          />
        </div>

        {/* Tabs lọc trạng thái: Tất cả / Điểm đón / Điểm trả */}
        <div
          role="group"
          aria-label="Lọc danh sách hành khách"
          className="grid grid-cols-3 gap-2 rounded-xl bg-slate-200/70 p-1 text-xs font-bold"
        >
          <button
            type="button"
            aria-pressed={activeTab === "ALL"}
            onClick={() => setActiveTab("ALL")}
            className={`py-1.5 rounded-lg transition-all cursor-pointer ${
              activeTab === "ALL" ? "bg-white text-slate-900 shadow-2xs" : "text-slate-600 hover:text-slate-900"
            }`}
          >
            Tất cả ({summary?.totalPassengers || 0})
          </button>
          <button
            type="button"
            aria-pressed={activeTab === "PICKUP"}
            onClick={() => setActiveTab("PICKUP")}
            className={`py-1.5 rounded-lg transition-all cursor-pointer ${
              activeTab === "PICKUP" ? "bg-white text-emerald-700 shadow-2xs" : "text-slate-600 hover:text-slate-900"
            }`}
          >
            Điểm đón ({(summary?.totalPassengers || 0) - (summary?.totalBoarded || 0)})
          </button>
          <button
            type="button"
            aria-pressed={activeTab === "DROPOFF"}
            onClick={() => setActiveTab("DROPOFF")}
            className={`py-1.5 rounded-lg transition-all cursor-pointer ${
              activeTab === "DROPOFF" ? "bg-white text-sky-700 shadow-2xs" : "text-slate-600 hover:text-slate-900"
            }`}
          >
            Điểm trả ({summary?.totalBoarded || 0})
          </button>
        </div>

        {/* Danh sách hành khách gom theo trạm */}
        {loading ? (
          <div role="status" className="space-y-2 py-12 text-center text-slate-500">
            <RefreshCw size={26} className="animate-spin mx-auto text-emerald-600" />
            <p className="text-sm font-medium">Đang tải danh sách đón trả khách...</p>
          </div>
        ) : error ? (
          <div
            role="alert"
            className="space-y-2 rounded-2xl border border-rose-200 bg-rose-50 p-5 text-center text-rose-700"
          >
            <AlertCircle size={28} className="mx-auto text-rose-500" />
            <p className="text-sm font-semibold m-0">{error}</p>
          </div>
        ) : groupedByStation.length === 0 ? (
          <div className="bg-white rounded-2xl p-8 border border-slate-200 text-center text-slate-500 space-y-2 shadow-2xs">
            <Users size={32} className="mx-auto text-slate-400" />
            <h4 className="text-sm font-bold text-slate-700 m-0">Không tìm thấy hành khách phù hợp</h4>
            <p className="text-xs text-slate-500 m-0">Thử tìm kiếm bằng từ khóa khác hoặc chuyển tab lọc.</p>
          </div>
        ) : (
          <div className="space-y-4">
            {groupedByStation.map((group) => (
              <section key={group.stationKey} className="space-y-2.5">
                {/* Tiêu đề nhóm theo trạm */}
                <div className="flex items-center justify-between px-3 py-2 rounded-xl bg-slate-200/60 border border-slate-200">
                  <div className="flex items-center gap-2 min-w-0">
                    <MapPin
                      size={15}
                      className={activeTab === "DROPOFF" ? "text-sky-600 shrink-0" : "text-emerald-600 shrink-0"}
                    />
                    <span className="text-xs font-extrabold text-slate-800 truncate">{group.stationLabel}</span>
                    <span
                      className={`text-[10px] font-bold px-1.5 py-0.5 rounded shrink-0 ${
                        activeTab === "DROPOFF" ? "bg-sky-100 text-sky-700" : "bg-emerald-100 text-emerald-700"
                      }`}
                    >
                      {activeTab === "DROPOFF" ? "Trạm trả" : "Trạm đón"}
                    </span>
                  </div>
                  <span className="text-[11px] font-extrabold text-slate-600 shrink-0">
                    {group.passengers.length} khách
                  </span>
                </div>

                <div className="flex flex-col gap-2.5">
                  {group.passengers.map((passenger) => (
                    <PassengerCard
                      key={passenger.ticketCode}
                      passenger={passenger}
                      onToggle={handleToggle}
                      disabled={saving}
                    />
                  ))}
                </div>
              </section>
            ))}
          </div>
        )}
      </main>
      </div>

      <Dialog
        open={Boolean(confirmUndoPassenger)}
        onOpenChange={(open) => {
          if (!open && !saving) setConfirmUndoPassenger(null);
        }}
      >
        <DialogContent
          aria-describedby={undefined}
          showCloseButton={false}
          className="max-w-[420px] rounded-2xl bg-white p-5 gap-4"
        >
          <div className="flex items-start gap-3">
            <div className="flex size-10 shrink-0 items-center justify-center rounded-full bg-rose-50 text-rose-600 border border-rose-200">
              <RotateCcw size={18} />
            </div>
            <div className="min-w-0 space-y-1">
              <DialogTitle className="m-0 text-base font-extrabold text-slate-900">
                Xác nhận hủy soát vé?
              </DialogTitle>
              {confirmUndoPassenger && (
                <p className="m-0 text-xs leading-relaxed text-slate-600">
                  Hoàn tác trạng thái <strong>Đã lên xe</strong> về <strong>Chờ đón</strong> cho hành khách{" "}
                  <strong>{confirmUndoPassenger.customerName}</strong> (ghế{" "}
                  <strong>{confirmUndoPassenger.seatCode}</strong> · mã{" "}
                  <strong>{confirmUndoPassenger.ticketCode}</strong>).
                </p>
              )}
            </div>
          </div>

          <div className="flex items-center gap-2 pt-1">
            <button
              type="button"
              disabled={saving}
              onClick={() => setConfirmUndoPassenger(null)}
              className="flex-1 rounded-xl border border-slate-200 bg-slate-100 py-2.5 text-xs font-bold text-slate-700 hover:bg-slate-200 cursor-pointer disabled:opacity-50"
            >
              Giữ nguyên
            </button>
            <button
              type="button"
              disabled={saving}
              onClick={() => confirmUndoPassenger && void executeToggle(confirmUndoPassenger.ticketCode)}
              className="flex-1 rounded-xl bg-rose-600 py-2.5 text-xs font-bold text-white hover:bg-rose-700 cursor-pointer disabled:opacity-50"
            >
              {saving ? "Đang xử lý..." : "Hủy soát vé"}
            </button>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  );
}
