// Màn hình 1: Lịch trình ca trực của tài xế (/driver/trips)
import React, { useEffect, useState } from "react";
import "@/features/driver/driver.css";
import {
  Calendar,
  AlertCircle,
  RefreshCw,
} from "lucide-react";
import { useUser } from "@/features/auth";
import { sessionApi } from "@/features/auth/session-api";
import { DriverHeader } from "./components/DriverHeader";
import { DriverTripCard } from "./components/DriverTripCard";
import { RouteStopModal } from "./components/RouteStopModal";
import { driverApi } from "./api/driverApi";
import type { DriverProfile, DriverTrip, DriverTripStop } from "./types/driver";

export default function DriverPage() {
  const { user } = useUser();

  const [selectedDate, setSelectedDate] = useState<string>(() => {
    return new Date().toISOString().split("T")[0];
  });
  const [driverProfile, setDriverProfile] = useState<DriverProfile | null>(null);
  const [trips, setTrips] = useState<DriverTrip[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);

  // Modal xem lộ trình trạm dừng
  const [selectedModalTrip, setSelectedModalTrip] = useState<{
    code: string;
    routeName: string;
    stops: DriverTripStop[];
  } | null>(null);

  // Tạo danh sách 5 ngày để tài xế cuộn ngang chọn
  const dateTabs = Array.from({ length: 5 }, (_, i) => {
    const d = new Date();
    d.setDate(d.getDate() + i);
    const dateStr = d.toISOString().split("T")[0];
    const label =
      i === 0
        ? "Hôm nay"
        : i === 1
        ? "Ngày mai"
        : d.toLocaleDateString("vi-VN", { weekday: "short", day: "numeric", month: "numeric" });
    return { dateStr, label, dayNumber: d.getDate() };
  });

  const loadTrips = async () => {
    setLoading(true);
    setError(null);
    try {
      let phone = user?.phoneNumber;
      if (!phone) {
        try {
          const profile = await sessionApi.getProfile();
          phone = profile.phoneNumber;
        } catch {
          // ignore
        }
      }

      const [profileData, tripsData] = await Promise.all([
        driverApi.getProfile(undefined, phone).catch(() => null),
        driverApi.getTrips(selectedDate, undefined, phone),
      ]);
      if (profileData && profileData.id) {
        setDriverProfile(profileData);
      }

      const rawTrips = tripsData || [];
      // Ghép thống kê đã đặt / đã soát vé và số lượng đón-trả từng trạm từ booking-service
      const enrichedTrips = await Promise.all(
        rawTrips.map(async (trip) => {
          try {
            const summary = await driverApi.getSummary(trip.tripCode);
            const passengers = summary?.passengers || [];
            const pickupByStation = new Map<string, number>();
            const dropOffByStation = new Map<string, number>();

            for (const p of passengers) {
              if (p.pickupStationId) {
                const key = String(p.pickupStationId);
                pickupByStation.set(key, (pickupByStation.get(key) || 0) + 1);
              }
              if (p.dropOffStationId) {
                const key = String(p.dropOffStationId);
                dropOffByStation.set(key, (dropOffByStation.get(key) || 0) + 1);
              }
            }

            const enrichedStops = (trip.stops || []).map((stop) => {
              const sid = String(stop.stationId);
              return {
                ...stop,
                pickupCount: pickupByStation.get(sid) || 0,
                dropOffCount: dropOffByStation.get(sid) || 0,
              };
            });

            return {
              ...trip,
              bookedCount: summary?.totalPassengers ?? trip.bookedCount ?? 0,
              boardedCount: summary?.totalBoarded ?? trip.boardedCount ?? 0,
              stops: enrichedStops,
            };
          } catch {
            return trip;
          }
        })
      );

      setTrips(enrichedTrips);
    } catch (err: any) {
      console.error("Lỗi khi tải lịch ca trực:", err);
      setError("Không thể tải danh sách chuyến xe. Vui lòng kiểm tra lại kết nối.");
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadTrips();
  }, [selectedDate, user?.phoneNumber]);

  const handleStartTrip = async (tripCode: string) => {
    if (!window.confirm(`Xác nhận bắt đầu xuất bến cho chuyến ${tripCode}?`)) return;
    try {
      await driverApi.updateTripStatus(tripCode, "RUNNING");
      await loadTrips();
    } catch (err: any) {
      alert("Lỗi khi cập nhật trạng thái chuyến: " + err.message);
    }
  };

  const handleCompleteTrip = async (tripCode: string) => {
    if (!window.confirm(`Xác nhận hoàn thành chuyến xe ${tripCode}?`)) return;
    try {
      await driverApi.updateTripStatus(tripCode, "COMPLETED");
      await loadTrips();
    } catch (err: any) {
      alert("Lỗi khi cập nhật trạng thái chuyến: " + err.message);
    }
  };

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col pb-12 font-sans antialiased">
      {/* Header riêng tài xế */}
      <DriverHeader
        title="Lịch trình ca trực"
        subtitle={
          driverProfile
            ? `Bác tài: ${driverProfile.fullName} (${driverProfile.licenseNumber})`
            : "Tài xế FUTA Bus Lines"
        }
      />

      {/* Main Container */}
      <main className="w-full max-w-xl mx-auto px-4 py-3 space-y-3.5">
        {/* Chọn ngày ca trực */}
        <div className="bg-white rounded-2xl p-3 border border-slate-200 shadow-2xs">
          <div className="text-[11px] font-bold text-slate-500 uppercase px-1 mb-2">Chọn ngày chạy</div>
          <div className="grid grid-cols-5 gap-1.5">
            {dateTabs.map((tab) => {
              const active = tab.dateStr === selectedDate;
              return (
                <button
                  key={tab.dateStr}
                  type="button"
                  onClick={() => setSelectedDate(tab.dateStr)}
                  className={`py-2 px-1 rounded-xl text-center transition-all cursor-pointer ${
                    active
                      ? "bg-emerald-600 text-white font-extrabold shadow-xs"
                      : "bg-slate-50 text-slate-600 hover:bg-slate-100 font-semibold"
                  }`}
                >
                  <div className="text-[10px] uppercase opacity-90 truncate">{tab.label}</div>
                  <div className="text-base leading-tight mt-0.5">{tab.dayNumber}</div>
                </button>
              );
            })}
          </div>
        </div>

        {/* Danh sách thẻ chuyến xe */}
        {loading ? (
          <div className="py-12 text-center text-slate-500 space-y-2">
            <RefreshCw size={28} className="animate-spin mx-auto text-emerald-600" />
            <p className="text-sm font-medium">Đang tải lịch trình ca trực...</p>
          </div>
        ) : error ? (
          <div className="bg-rose-50 border border-rose-200 rounded-2xl p-5 text-center text-rose-700 space-y-3">
            <AlertCircle size={32} className="mx-auto text-rose-500" />
            <p className="text-sm font-semibold m-0">{error}</p>
            <button
              type="button"
              onClick={loadTrips}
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
              Trung tâm điều hành chưa phân công chuyến xe cho bạn vào ngày đã chọn. Vui lòng chuyển ngày khác để xem ca trực.
            </p>
          </div>
        ) : (
          <div className="space-y-4">
            {trips.map((trip) => (
              <DriverTripCard
                key={trip.tripCode}
                trip={trip}
                onStartTrip={handleStartTrip}
                onCompleteTrip={handleCompleteTrip}
                onViewStops={setSelectedModalTrip}
              />
            ))}
          </div>
        )}
      </main>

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
