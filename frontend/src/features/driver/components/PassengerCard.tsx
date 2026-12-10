// Thẻ thông tin hành khách trong danh sách đón/trả
import React from "react";
import { Phone, CheckCircle2 } from "lucide-react";
import { useToast } from "@/components/shared/toast/toast-context";
import type { DriverPassenger } from "../types/driver";

interface PassengerCardProps {
  passenger: DriverPassenger;
  disabled?: boolean;
  onToggle: (ticketCode: string) => void;
}

export function PassengerCard({ passenger, onToggle, disabled }: PassengerCardProps) {
  const toast = useToast();
  const isBoarded = passenger.boarded;
  const isFloor2 = passenger.seatCode.startsWith("B");

  async function handleCallClick(event: React.MouseEvent<HTMLAnchorElement>, phone: string) {
    const isMobile = /Android|iPhone|iPad|iPod|Mobile/i.test(navigator.userAgent);
    if (isMobile) return;
    event.preventDefault();
    try {
      await navigator.clipboard?.writeText(phone);
      toast.success(`Đã sao chép SĐT ${phone} (${passenger.customerName})`);
    } catch {
      toast.info(`SĐT hành khách: ${phone}`);
    }
  }

  return (
    <div
      className={`min-w-0 bg-white rounded-2xl border p-4 shadow-2xs transition-all ${
        isBoarded ? "border-emerald-200 bg-emerald-50/20" : "border-slate-200 hover:border-slate-300"
      }`}
    >
      <div className="flex items-start justify-between gap-3">
        {/* Huy hiệu số ghế cỡ lớn */}
        <div
          className={`w-14 h-14 rounded-xl flex flex-col items-center justify-center shrink-0 border-2 font-black ${
            isFloor2 ? "bg-purple-50 border-purple-200 text-purple-700" : "bg-amber-50 border-amber-200 text-amber-700"
          }`}
        >
          <span className="text-lg leading-none">{passenger.seatCode}</span>
          <span className="text-[9px] font-bold mt-0.5 opacity-80">{isFloor2 ? "TẦNG TRÊN" : "TẦNG DƯỚI"}</span>
        </div>

        {/* Thông tin khách hàng */}
        <div className="flex-1 min-w-0">
          <div className="flex items-center gap-2">
            <h4 className="text-base font-extrabold text-slate-900 m-0 truncate">{passenger.customerName}</h4>
            {isBoarded ? (
              <span className="text-[10px] font-extrabold px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800 shrink-0">
                Đã lên xe
              </span>
            ) : (
              <span className="text-[10px] font-extrabold px-2 py-0.5 rounded-full bg-amber-100 text-amber-800 shrink-0">
                Chờ đón
              </span>
            )}
          </div>

          <div className="text-xs text-slate-500 font-medium mt-1 [overflow-wrap:anywhere]">
            <span>
              Mã: <strong className="text-slate-700">{passenger.ticketCode}</strong>
            </span>
          </div>

          {passenger.customerPhone && (
            <div className="text-xs text-slate-600 font-semibold mt-1">SĐT: {passenger.customerPhone}</div>
          )}

          {(passenger.pickupStationName || passenger.dropOffStationName) && (
            <div className="text-[11px] text-slate-500 mt-1 truncate">
              {passenger.pickupStationName || "Điểm đón"} → {passenger.dropOffStationName || "Điểm trả"}
            </div>
          )}
        </div>
      </div>

      {/* Hàng nút thao tác nhanh: Gọi điện & Đổi trạng thái */}
      <div className="flex items-center gap-2 mt-3 pt-3 border-t border-slate-100">
        {passenger.customerPhone ? (
          <a
            href={`tel:${passenger.customerPhone}`}
            onClick={(event) => void handleCallClick(event, passenger.customerPhone!)}
            className="flex-1 py-2 px-3 rounded-xl bg-slate-100 hover:bg-slate-200 text-slate-700 font-bold text-xs flex items-center justify-center gap-1.5 transition-colors text-decoration-none"
          >
            <Phone size={14} className="text-emerald-600" /> Gọi khách
          </a>
        ) : (
          <button
            type="button"
            disabled
            className="flex-1 py-2 px-3 rounded-xl bg-slate-50 text-slate-400 font-bold text-xs flex items-center justify-center gap-1.5 opacity-50 cursor-not-allowed"
          >
            <Phone size={14} /> Không có SĐT
          </button>
        )}

        <button
          type="button"
          disabled={disabled}
          onClick={() => onToggle(passenger.ticketCode)}
          className={`flex-1 py-2 px-3 rounded-xl font-bold text-xs flex items-center justify-center gap-1.5 transition-all cursor-pointer ${
            isBoarded
              ? "bg-slate-100 hover:bg-rose-50 text-slate-600 hover:text-rose-600 border border-slate-200 hover:border-rose-200"
              : "bg-emerald-700 hover:bg-emerald-800 text-white shadow-xs"
          }`}
        >
          <CheckCircle2 size={14} />
          {isBoarded ? "Hủy soát vé" : "Soát vé (Lên xe)"}
        </button>
      </div>
    </div>
  );
}
