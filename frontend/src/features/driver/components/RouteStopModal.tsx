import { X, MapPin, Clock } from "lucide-react";
import { Dialog, DialogContent, DialogTitle } from "@/components/ui/dialog";
import type { DriverTripStop } from "../types/driver";

interface RouteStopModalProps {
  isOpen: boolean;
  onClose: () => void;
  tripCode: string;
  routeName: string;
  stops: DriverTripStop[];
}

export function RouteStopModal({ isOpen, onClose, tripCode, routeName, stops }: RouteStopModalProps) {
  return (
    <Dialog
      open={isOpen}
      onOpenChange={(open) => {
        if (!open) onClose();
      }}
    >
      <DialogContent
        aria-describedby={undefined}
        showCloseButton={false}
        className="flex max-h-[85dvh] flex-col gap-0 overflow-hidden rounded-t-3xl sm:rounded-2xl bg-white p-0 max-w-[500px] sm:max-w-[500px]"
      >
        {/* Modal Header */}
        <div className="flex items-center justify-between gap-3 border-b border-slate-100 bg-slate-50/50 px-5 py-4">
          <div className="min-w-0 [overflow-wrap:anywhere]">
            <div className="text-xs font-bold text-emerald-700 uppercase tracking-wider">
              Lộ trình trạm dừng • {tripCode}
            </div>
            <DialogTitle className="m-0 text-base leading-snug font-bold text-slate-800">{routeName}</DialogTitle>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Đóng"
            className="flex size-8 shrink-0 items-center justify-center rounded-full bg-slate-200/80 text-slate-600 transition-colors hover:bg-slate-300"
          >
            <X size={18} />
          </button>
        </div>

        {/* Modal Body - Stepper */}
        <div className="p-5 overflow-y-auto space-y-4">
          {stops.length === 0 ? (
            <p className="text-center text-slate-500 py-6 text-sm">Chưa có thông tin trạm dừng cho chuyến này.</p>
          ) : (
            <div className="relative pl-6 space-y-6 before:absolute before:left-[11px] before:top-2 before:bottom-2 before:w-[2px] before:bg-slate-200">
              {stops.map((stop, idx) => {
                const isFirst = idx === 0;
                const isLast = idx === stops.length - 1;

                return (
                  <div key={stop.stopOrder} className="relative flex flex-col gap-1">
                    {/* Stepper Dot */}
                    <div
                      className={`absolute -left-[30px] top-0.5 w-5 h-5 rounded-full border-2 flex items-center justify-center text-[10px] font-bold ${
                        isFirst
                          ? "bg-emerald-700 border-emerald-200 text-white"
                          : isLast
                            ? "bg-rose-700 border-rose-200 text-white"
                            : "bg-white border-slate-400 text-slate-600"
                      }`}
                    >
                      {stop.stopOrder}
                    </div>

                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0 [overflow-wrap:anywhere]">
                        <h4 className="m-0 flex flex-wrap items-center gap-1.5 text-sm font-bold text-slate-800">
                          {stop.stationName}
                          {isFirst && (
                            <span className="text-[10px] font-bold px-1.5 py-0.5 rounded bg-emerald-50 text-emerald-700">
                              Bến xuất phát
                            </span>
                          )}
                          {isLast && (
                            <span className="text-[10px] font-bold px-1.5 py-0.5 rounded bg-rose-50 text-rose-700">
                              Bến đích
                            </span>
                          )}
                        </h4>
                        <p className="text-xs text-slate-500 flex items-center gap-1 mt-0.5 m-0">
                          <MapPin size={12} className="shrink-0" /> {stop.stationAddress}
                        </p>
                      </div>

                      {/* Estimated time */}
                      {stop.estimatedTime && (
                        <span className="text-xs font-bold text-slate-700 bg-slate-100 px-2 py-1 rounded-md shrink-0 flex items-center gap-1">
                          <Clock size={12} />
                          {new Date(stop.estimatedTime).toLocaleTimeString("vi-VN", {
                            hour: "2-digit",
                            minute: "2-digit",
                            timeZone: "Asia/Ho_Chi_Minh",
                          })}
                        </span>
                      )}
                    </div>

                    {/* Pick-up / Drop-off badges */}
                    <div className="flex flex-wrap items-center gap-2 mt-1">
                      {(stop.allowPickup || (stop.pickupCount || 0) > 0) && (
                        <span
                          className={`text-[11px] font-bold px-2 py-0.5 rounded border ${
                            (stop.pickupCount || 0) > 0
                              ? "bg-emerald-100 text-emerald-800 border-emerald-300"
                              : "bg-slate-50 text-slate-500 border-slate-200"
                          }`}
                        >
                          Đón {stop.pickupCount || 0} khách
                        </span>
                      )}
                      {(stop.allowDropOff || (stop.dropOffCount || 0) > 0) && (
                        <span
                          className={`text-[11px] font-bold px-2 py-0.5 rounded border ${
                            (stop.dropOffCount || 0) > 0
                              ? "bg-sky-100 text-sky-800 border-sky-300"
                              : "bg-slate-50 text-slate-500 border-slate-200"
                          }`}
                        >
                          Trả {stop.dropOffCount || 0} khách
                        </span>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        {/* Modal Footer */}
        <div className="p-4 border-t border-slate-100 bg-slate-50">
          <button
            type="button"
            onClick={onClose}
            className="w-full py-2.5 rounded-xl bg-slate-800 hover:bg-slate-900 text-white font-bold text-sm transition-colors"
          >
            Đóng bảng lộ trình
          </button>
        </div>
      </DialogContent>
    </Dialog>
  );
}
