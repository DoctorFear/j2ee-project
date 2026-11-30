// Popup Bottom Sheet: Chi tiết kết quả sau khi soát vé thành công
import React from "react";
import { CheckCircle2 } from "lucide-react";
import type { CheckInResult } from "../types/driver";

interface ScanResultModalProps {
  result: CheckInResult | null;
  onClose: () => void;
}

export function ScanResultModal({ result, onClose }: ScanResultModalProps) {
  if (!result) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center bg-black/60 backdrop-blur-xs p-4 animate-in fade-in">
      <div className="bg-slate-900 border border-slate-800 rounded-3xl w-full max-w-md p-6 text-white shadow-2xl space-y-4 animate-in slide-in-from-bottom-5">
        <div className="w-12 h-1 bg-slate-700 rounded-full mx-auto"></div>

        <div className="flex items-center gap-3">
          <div className="w-12 h-12 rounded-2xl bg-emerald-500/20 text-emerald-400 flex items-center justify-center shrink-0 border border-emerald-500/30">
            <CheckCircle2 size={28} />
          </div>
          <div>
            <span className="text-[11px] font-extrabold text-emerald-400 uppercase tracking-wider">Hợp lệ</span>
            <h3 className="text-lg font-black text-white m-0">Soát vé thành công!</h3>
          </div>
        </div>

        {/* Chi tiết vé vừa soát */}
        <div className="bg-slate-800/80 rounded-2xl p-4 border border-slate-700/60 space-y-2.5">
          <div className="flex justify-between items-center text-xs">
            <span className="text-slate-400">Mã vé:</span>
            <span className="font-extrabold text-orange-400">{result.ticketCode}</span>
          </div>
          <div className="flex justify-between items-center text-xs">
            <span className="text-slate-400">Vị trí ghế:</span>
            <span className="font-black text-white text-base px-2 py-0.5 rounded-md bg-slate-700 border border-slate-600">
              {result.seatCode}
            </span>
          </div>
          <div className="flex justify-between items-center text-xs">
            <span className="text-slate-400">Hành khách:</span>
            <span className="font-bold text-slate-200">{result.customerName}</span>
          </div>
          <div className="flex justify-between items-center text-xs">
            <span className="text-slate-400">Điểm đón:</span>
            <span className="font-semibold text-slate-300">{result.pickupStationName}</span>
          </div>
        </div>

        <button
          type="button"
          onClick={onClose}
          className="w-full py-3 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-sm transition-colors cursor-pointer shadow-md"
        >
          Tiếp tục soát vé khác
        </button>
      </div>
    </div>
  );
}
