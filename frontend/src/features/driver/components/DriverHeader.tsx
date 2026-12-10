import React from "react";
import { useNavigate } from "react-router-dom";
import { Truck, LogOut, ShieldCheck } from "lucide-react";
import { useUser } from "@/features/auth";

interface DriverHeaderProps {
  title?: string;
  subtitle?: string;
  driverCode?: string;
}

export const DriverHeader: React.FC<DriverHeaderProps> = ({
  title = "Wyno Driver",
  subtitle = "Ca trực & Soát vé",
  driverCode,
}) => {
  const { user, logoutClient } = useUser();
  const navigate = useNavigate();

  const handleLogout = async () => {
    try {
      await logoutClient();
    } finally {
      navigate("/login");
    }
  };

  const employeeCode = driverCode || (user?.id ? `TX-${String(user.id).padStart(4, "0")}` : "TX-0001");

  return (
    <header className="sticky top-0 z-30 bg-white/95 backdrop-blur-md border-b border-slate-200 px-4 py-3 shadow-2xs">
      <div className="flex items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          <div className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-gradient-to-tr from-emerald-600 to-teal-500 text-white shadow-xs">
            <Truck size={20} />
          </div>
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-1.5">
              <h1 className="text-base font-bold text-slate-800 leading-tight m-0">{title}</h1>
              <span className="text-[10px] font-bold px-1.5 py-0.5 rounded bg-emerald-50 text-emerald-700 border border-emerald-200 flex items-center gap-1">
                <ShieldCheck size={11} /> {employeeCode}
              </span>
            </div>
            <p className="m-0 break-words text-xs font-semibold text-emerald-700">{subtitle}</p>
          </div>
        </div>

        <div className="flex shrink-0 items-center gap-2">
          <button
            type="button"
            aria-label="Đăng xuất"
            onClick={handleLogout}
            title="Đăng xuất"
            className="w-9 h-9 rounded-full bg-rose-50 hover:bg-rose-100 text-rose-600 flex items-center justify-center transition-colors cursor-pointer border border-rose-200"
          >
            <LogOut size={16} />
          </button>
        </div>
      </div>
    </header>
  );
};
