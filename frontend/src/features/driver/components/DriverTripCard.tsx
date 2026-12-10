// Thẻ chuyến xe trong lịch ca trực tài xế
import React from "react";
import { Link } from "react-router-dom";
import { Clock, MapPin, Users, QrCode, Route as RouteIcon, Play, CheckCircle2 } from "lucide-react";
import type { DriverTrip, DriverTripStop } from "../types/driver";

interface DriverTripCardProps {
  trip: DriverTrip;
  saving: boolean;
  onStartTrip: (code: string) => void;
  onCompleteTrip: (code: string) => void;
  onViewStops: (modalData: { code: string; routeName: string; stops: DriverTripStop[] }) => void;
}

export function DriverTripCard({ trip, onStartTrip, onCompleteTrip, onViewStops, saving }: DriverTripCardProps) {
  const isScheduled = trip.tripStatus === "SCHEDULED";
  const isRunning = trip.tripStatus === "RUNNING";
  const canCheckIn = isScheduled || isRunning;

  const depTime = trip.departureAt
    ? new Date(trip.departureAt).toLocaleTimeString("vi-VN", {
        hour: "2-digit",
        minute: "2-digit",
        timeZone: "Asia/Ho_Chi_Minh",
      })
    : "--:--";
  const arrTime = trip.arrivalAt
    ? new Date(trip.arrivalAt).toLocaleTimeString("vi-VN", {
        hour: "2-digit",
        minute: "2-digit",
        timeZone: "Asia/Ho_Chi_Minh",
      })
    : "--:--";

  const renderStatusBadge = (status: string) => {
    switch (status) {
      case "RUNNING":
        return (
          <span className="text-xs font-bold px-2.5 py-1 rounded-full bg-emerald-100 text-emerald-800 flex items-center gap-1 animate-pulse">
            <span className="w-2 h-2 rounded-full bg-emerald-700"></span> Đang chạy
          </span>
        );
      case "COMPLETED":
        return (
          <span className="text-xs font-bold px-2.5 py-1 rounded-full bg-slate-100 text-slate-700">Đã hoàn thành</span>
        );
      case "CANCELLED":
        return (
          <span className="text-xs font-bold px-2.5 py-1 rounded-full bg-rose-100 text-rose-800">Đã hủy chuyến</span>
        );
      default:
        return (
          <span className="text-xs font-bold px-2.5 py-1 rounded-full bg-amber-100 text-amber-800">Sắp xuất bến</span>
        );
    }
  };

  return (
    <div className="bg-white rounded-2xl border border-slate-200 shadow-xs overflow-hidden transition-all hover:border-slate-300">
      {/* Header thẻ chuyến */}
      <div className="p-4 border-b border-slate-100 flex items-center justify-between bg-slate-50/50">
        <div className="flex items-center gap-2">
          <span className="font-extrabold text-sm text-slate-900">{trip.tripCode}</span>
          <span className="text-xs font-semibold px-2 py-0.5 rounded bg-slate-200/80 text-slate-700">
            {trip.licensePlate || "Xe Wyno"}
          </span>
          <span className="text-[11px] font-bold px-2 py-0.5 rounded bg-emerald-50 text-emerald-700 border border-emerald-200">
            {trip.driverRole === "RELIEF" ? "Tài xế phụ" : "Tài xế chính"}
          </span>
        </div>
        {renderStatusBadge(trip.tripStatus)}
      </div>

      {/* Thân thẻ chuyến */}
      <div className="p-4 space-y-3.5">
        {/* Tuyến đường & Giờ chạy */}
        <div>
          <h3 className="text-base font-extrabold text-slate-800 m-0">{trip.routeName || "Chuyến xe liên tỉnh"}</h3>
          <div className="text-xs text-slate-500 font-medium mt-0.5">
            Loại xe: <span className="font-bold text-slate-700">{trip.vehicleType || "Giường nằm"}</span> •{" "}
            {trip.capacity} chỗ
          </div>
        </div>

        {/* Timeline xuất bến - đến bến */}
        <div className="grid grid-cols-2 gap-3 bg-slate-50 rounded-xl p-3 border border-slate-100">
          <div>
            <div className="text-[11px] font-bold text-emerald-700 flex items-center gap-1 uppercase">
              <Clock size={12} /> Giờ xuất bến
            </div>
            <div className="text-lg font-black text-slate-800 mt-0.5">{depTime}</div>
            <div className="mt-0.5 truncate text-[11px] text-slate-500 lg:whitespace-normal lg:[overflow-wrap:anywhere]">
              {trip.stops?.[0]?.stationName || "Bến đầu tuyến"}
            </div>
          </div>

          <div className="border-l border-slate-200 pl-3">
            <div className="text-[11px] font-bold text-sky-700 flex items-center gap-1 uppercase">
              <MapPin size={12} /> Giờ dự kiến đến
            </div>
            <div className="text-lg font-black text-slate-800 mt-0.5">{arrTime}</div>
            <div className="mt-0.5 truncate text-[11px] text-slate-500 lg:whitespace-normal lg:[overflow-wrap:anywhere]">
              {trip.stops?.[trip.stops.length - 1]?.stationName || "Bến cuối tuyến"}
            </div>
          </div>
        </div>

        {/* Tiến độ đã đặt / sức chứa & đã soát vé */}
        <div className="bg-slate-50 rounded-xl p-3 border border-slate-100 space-y-2">
          <div className="flex items-center justify-between text-xs">
            <span className="font-bold text-slate-600">
              Đã đặt:{" "}
              <strong className="text-slate-900">
                {trip.bookedCount ?? "—"}/{trip.capacity}
              </strong>{" "}
              ghế
            </span>
            <span className="font-bold text-emerald-700">
              Đã soát vé:{" "}
              <strong>
                {trip.boardedCount ?? "—"}/{trip.bookedCount ?? "—"}
              </strong>{" "}
              khách
            </span>
          </div>
          <div className="w-full bg-slate-200/80 rounded-full h-2 overflow-hidden flex">
            <div
              className="bg-emerald-700 h-2 transition-all duration-300"
              style={{
                width: `${
                  trip.capacity ? Math.min(100, Math.round(((trip.boardedCount ?? 0) / trip.capacity) * 100)) : 0
                }%`,
              }}
              title="Đã soát vé"
            />
            <div
              className="bg-amber-400 h-2 transition-all duration-300"
              style={{
                width: `${
                  trip.capacity
                    ? Math.min(
                        100,
                        Math.round(
                          (Math.max(0, (trip.bookedCount ?? 0) - (trip.boardedCount ?? 0)) / trip.capacity) * 100
                        )
                      )
                    : 0
                }%`,
              }}
              title="Đã đặt, chờ lên xe"
            />
          </div>
        </div>

        {/* Nút thao tác vận hành trạng thái */}
        <div className="flex items-center gap-2">
          {isScheduled && (
            <button
              type="button"
              disabled={saving}
              onClick={() => onStartTrip(trip.tripCode)}
              className="flex-1 py-2 px-3 rounded-xl bg-emerald-700 hover:bg-emerald-800 text-white font-bold text-xs flex items-center justify-center gap-1.5 transition-colors cursor-pointer"
            >
              <Play size={14} /> Bắt đầu xuất bến
            </button>
          )}

          {isRunning && (
            <button
              type="button"
              disabled={saving}
              onClick={() => onCompleteTrip(trip.tripCode)}
              className="flex-1 py-2 px-3 rounded-xl bg-slate-800 hover:bg-slate-900 text-white font-bold text-xs flex items-center justify-center gap-1.5 transition-colors cursor-pointer"
            >
              <CheckCircle2 size={14} /> Hoàn thành chuyến xe
            </button>
          )}

          <button
            type="button"
            onClick={() =>
              onViewStops({
                code: trip.tripCode,
                routeName: trip.routeName,
                stops: trip.stops || [],
              })
            }
            className="py-2 px-3 rounded-xl bg-slate-100 hover:bg-slate-200 text-slate-700 font-bold text-xs flex items-center gap-1 transition-colors cursor-pointer"
          >
            <RouteIcon size={14} /> Lộ trình ({trip.stops?.length || 0} trạm)
          </button>
        </div>

        {/* Hai nút chuyển màn hình chính */}
        <div className={`grid ${canCheckIn ? "grid-cols-2" : "grid-cols-1"} gap-2.5 pt-1`}>
          <Link
            to={`/driver/trips/${encodeURIComponent(trip.tripCode)}/passengers`}
            className="py-2.5 px-3 rounded-xl bg-emerald-50 hover:bg-emerald-100 text-emerald-700 font-extrabold text-xs flex items-center justify-center gap-1.5 border border-emerald-200 transition-colors text-decoration-none"
          >
            <Users size={15} /> Danh sách đón/trả
          </Link>

          {canCheckIn && (
            <Link
              to={`/driver/trips/${encodeURIComponent(trip.tripCode)}/scan`}
              className="py-2.5 px-3 rounded-xl bg-emerald-700 hover:bg-emerald-800 text-white! font-extrabold text-xs flex items-center justify-center gap-1.5 transition-colors text-decoration-none shadow-xs"
            >
              <QrCode size={15} /> Quét vé QR
            </Link>
          )}
        </div>
      </div>
    </div>
  );
}
