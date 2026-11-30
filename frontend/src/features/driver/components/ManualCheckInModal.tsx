// Hộp thoại nhập mã vé hoặc 4 số cuối số điện thoại thủ công
import React, { useState } from "react";
import { Keyboard, X } from "lucide-react";

interface ManualCheckInModalProps {
  isOpen: boolean;
  onClose: () => void;
  onSubmit: (param: { ticketCode?: string; last4Phone?: string }) => Promise<void>;
}

export function ManualCheckInModal({ isOpen, onClose, onSubmit }: ManualCheckInModalProps) {
  const [inputVal, setInputVal] = useState("");
  const [submitting, setSubmitting] = useState(false);

  if (!isOpen) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const val = inputVal.trim();
    if (!val) return;

    setSubmitting(true);
    try {
      if (val.length === 4 && /^\d+$/.test(val)) {
        await onSubmit({ last4Phone: val });
      } else {
        await onSubmit({ ticketCode: val });
      }
      onClose();
      setInputVal("");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 backdrop-blur-xs p-4 animate-in fade-in">
      <div className="bg-slate-900 border border-slate-800 rounded-2xl w-full max-w-md p-5 text-white shadow-2xl space-y-4">
        <div className="flex items-center justify-between">
          <h3 className="text-base font-bold m-0 flex items-center gap-2">
            <Keyboard size={18} className="text-orange-500" /> Nhập vé thủ công
          </h3>
          <button
            type="button"
            onClick={onClose}
            className="w-8 h-8 rounded-full bg-slate-800 text-slate-400 hover:text-white flex items-center justify-center cursor-pointer"
          >
            <X size={16} />
          </button>
        </div>

        <p className="text-xs text-slate-400 m-0">
          Nhập <strong>mã vé đầy đủ</strong> (vd: SEED-T01-A01) hoặc <strong>4 số cuối số điện thoại</strong> của khách hàng (vd: 5601):
        </p>

        <form onSubmit={handleSubmit} className="space-y-4">
          <input
            type="text"
            autoFocus
            placeholder="Nhập mã vé hoặc 4 số cuối SĐT..."
            value={inputVal}
            onChange={(e) => setInputVal(e.target.value)}
            className="w-full px-4 py-3 rounded-xl bg-slate-800 border border-slate-700 text-white text-sm focus:outline-none focus:border-orange-500 transition-colors"
          />

          <div className="flex items-center justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 font-semibold text-xs cursor-pointer"
            >
              Hủy
            </button>
            <button
              type="submit"
              disabled={submitting || !inputVal.trim()}
              className="px-5 py-2.5 rounded-xl bg-orange-600 hover:bg-orange-700 disabled:opacity-50 text-white font-bold text-xs cursor-pointer"
            >
              {submitting ? "Đang soát..." : "Xác nhận soát vé"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
