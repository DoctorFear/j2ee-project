// Màn hình 1: Lịch trình ca trực của tài xế (/driver/trips)
import { useEffect, useRef, useState } from "react";
import { Calendar, AlertCircle, RefreshCw } from "lucide-react";
import { useClock, vietnamLocalDateTime } from "@/lib/useClock";
import { useToast } from "@/components/shared/toast/toast-context";
import { DriverHeader } from "./components/DriverHeader";
import { DriverTripCard } from "./components/DriverTripCard";
import { RouteStopModal } from "./components/RouteStopModal";
import { driverApi } from "./api/driverApi";
import type { DriverProfile, DriverTrip, DriverTripStop } from "./types/driver";

export default function DriverPage() {
  const toast = useToast();
  const now = useClock();
  const today = vietnamLocalDateTime(now).slice(0, 10);
  const [date, setSelectedDate] = useState("");
  const selectedDate = date || today;
  const [revision, setRevision] = useState(0);
  const [driverProfile, setDriverProfile] = useState<DriverProfile | null>(null);
  const [schedule, setSchedule] = useState<{ key: string; trips: DriverTrip[]; error?: string }>();
  const runningAction = useRef(false);
  const [saving, setSaving] = useState(false);
  const scheduleKey = `${selectedDate}:${revision}`;
  const current = schedule?.key === scheduleKey ? schedule : undefined;
  const trips = current?.trips ?? [];
  const loading = !current;
  const error = current?.error;
  const reload = () => setRevision((value) => value + 1);

  // Modal xem lộ trình trạm dừng
  const [selectedModalTrip, setSelectedModalTrip] = useState<{
    code: string;
    routeName: string;
    stops: DriverTripStop[];
  } | null>(null);

  // Tạo danh sách 5 ngày để tài xế cuộn ngang chọn
  const dateTabs = Array.from({ length: 5 }, (_, i) => {
    const day = new Date(`${today}T12:00:00+07:00`);
    day.setUTCDate(day.getUTCDate() + i);
    const dateStr = vietnamLocalDateTime(day).slice(0, 10);
    const label =
      i === 0
        ? "Hôm nay"
        : i === 1
          ? "Ngày mai"
          : day.toLocaleDateString("vi-VN", {
              weekday: "short",
              day: "numeric",
              month: "numeric",
              timeZone: "Asia/Ho_Chi_Minh",
            });
    return { dateStr, label, dayNumber: Number(dateStr.slice(-2)) };
  });

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    driverApi
      .getProfile(signal)
      .then((profile) => {
        if (!signal.aborted && profile?.id) setDriverProfile(profile);
      })
      .catch(() => {
        // Lịch di chuyển vẫn có thể hiển thị khi phần tên tài xế không tải được.
      });
    return () => controller.abort();
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    driverApi
      .getTrips(selectedDate, signal)
      .then((trips) =>
        Promise.all(
          trips.map(async (trip) => {
            try {
              const summary = await driverApi.getSummary(trip.tripCode, signal);
              return { ...trip, bookedCount: summary.totalPassengers, boardedCount: summary.totalBoarded };
            } catch {
              return { ...trip, bookedCount: null, boardedCount: null };
            }
          })
        )
      )
      .then((trips) => {
        if (!signal.aborted) setSchedule({ key: scheduleKey, trips });
      })
      .catch((error) => {
        if (!signal.aborted) {
          setSchedule({
            key: scheduleKey,
            trips: [],
            error: error instanceof Error ? error.message : "Không tải được lịch ca trực.",
          });
        }
      });
    return () => controller.abort();
  }, [selectedDate, scheduleKey]);

  async function updateTrip(tripCode: string, status: "RUNNING" | "COMPLETED") {
    if (runningAction.current) return;
    const operation = status === "RUNNING" ? "bắt đầu xuất bến" : "hoàn thành";
    if (!window.confirm(`Xác nhận ${operation} chuyến ${tripCode}?`)) return;
    runningAction.current = true;
    setSaving(true);
    try {
      await driverApi.updateTripStatus(tripCode, status);
      reload();
    } catch (error) {
      toast.error(error instanceof Error ? error.message : "Không cập nhật được trạng thái chuyến.");
    } finally {
      runningAction.current = false;
      setSaving(false);
    }
  }

  return (
    <div className="min-h-screen bg-slate-200/70 flex justify-center font-sans antialiased">
      <div className="w-full max-w-[500px] min-h-screen bg-slate-50 flex flex-col pb-12 sm:shadow-xl sm:border-x sm:border-slate-200/80">
        {/* Header riêng tài xế */}
        <DriverHeader
          title="Lịch trình ca trực"
          subtitle={
            driverProfile
              ? `Bác tài: ${driverProfile.fullName} (${driverProfile.licenseNumber})`
              : "Tài xế Wyno Bus Lines"
          }
        />

        {/* Main Container */}
        <main className="w-full space-y-3.5 px-3.5 py-3.5">
          {/* Chọn ngày ca trực */}
          <div className="bg-white rounded-2xl p-3 border border-slate-200 shadow-2xs">
            <div className="text-[11px] font-bold text-slate-500 uppercase px-1 mb-2">Chọn ngày chạy</div>
            <div className="flex gap-1.5 overflow-x-auto pb-0.5">
              {dateTabs.map((tab) => {
                const active = tab.dateStr === selectedDate;
                return (
                  <button
                    key={tab.dateStr}
                    type="button"
                    aria-pressed={active}
                    onClick={() => setSelectedDate(tab.dateStr)}
                    className={`min-w-[74px] flex-1 py-2.5 px-1.5 rounded-xl text-center transition-all cursor-pointer shrink-0 ${
                      active
                        ? "bg-emerald-600 text-white font-extrabold shadow-xs"
                        : "bg-slate-50 text-slate-600 hover:bg-slate-100 font-semibold"
                    }`}
                  >
                    <div className="text-[10px] uppercase truncate">{tab.label}</div>
                    <div className="text-base leading-tight mt-0.5">{tab.dayNumber}</div>
                  </button>
                );
              })}
            </div>
          </div>

        {/* Danh sách thẻ chuyến xe */}
        {loading ? (
          <div role="status" className="space-y-2 py-12 text-center text-slate-500">
            <RefreshCw size={28} className="animate-spin mx-auto text-emerald-600" />
            <p className="text-sm font-medium">Đang tải lịch trình ca trực...</p>
          </div>
        ) : error ? (
          <div
            role="alert"
            className="space-y-3 rounded-2xl border border-rose-200 bg-rose-50 p-5 text-center text-rose-700"
          >
            <AlertCircle size={32} className="mx-auto text-rose-500" />
            <p className="text-sm font-semibold m-0">{error}</p>
            <button
              type="button"
              onClick={reload}
              className="px-4 py-2 bg-rose-600 text-white rounded-xl text-xs font-bold hover:bg-rose-700"
            >
              Thử lại
            </button>
          </div>
        ) : trips.length === 0 ? (
          <div className="bg-white rounded-2xl p-8 border border-slate-200 text-center text-slate-500 space-y-3 shadow-2xs">
            <div className="w-14 h-14 rounded-full bg-slate-100 flex items-center justify-center mx-auto text-slate-400">
              <Calendar size={28} />
            </div>
            <h3 className="text-base font-bold text-slate-700 m-0">Không có ca trực nào trong ngày này</h3>
            <p className="text-xs text-slate-500 m-0 max-w-xs mx-auto">
              Trung tâm điều hành chưa phân công chuyến xe cho bạn vào ngày đã chọn. Vui lòng chuyển ngày khác để xem ca
              trực.
            </p>
          </div>
        ) : (
          <div className="flex flex-col gap-3.5">
            {trips.map((trip) => (
              <DriverTripCard
                key={trip.tripCode}
                trip={trip}
                onStartTrip={(code) => void updateTrip(code, "RUNNING")}
                onCompleteTrip={(code) => void updateTrip(code, "COMPLETED")}
                saving={saving}
                onViewStops={setSelectedModalTrip}
              />
            ))}
          </div>
        )}
      </main>
      </div>

      {/* Modal lộ trình trạm dừng */}
      {selectedModalTrip && (
        <RouteStopModal
          isOpen={true}
          onClose={() => setSelectedModalTrip(null)}
          tripCode={selectedModalTrip.code}
          routeName={selectedModalTrip.routeName}
          stops={selectedModalTrip.stops}
        />
      )}
    </div>
  );
}
