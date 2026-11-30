// Màn hình 2: Danh sách đón/trả khách theo chuỗi trạm dừng (/driver/trips/:code/passengers)
import React, { useEffect, useState, useMemo } from "react";
import "@/features/driver/driver.css";
import { useParams, Link } from "react-router-dom";
import {
  ArrowLeft,
  Search,
  QrCode,
  RefreshCw,
  AlertCircle,
  Users,
} from "lucide-react";
import { DriverHeader } from "../components/DriverHeader";
import { PassengerCard } from "../components/PassengerCard";
import { driverApi } from "../api/driverApi";
import type { DriverTripSummary } from "../types/driver";

export default function DriverPassengersPage() {
  const { code: tripCode } = useParams<{ code: string }>();

  const [summary, setSummary] = useState<DriverTripSummary | null>(null);
  const [loading, setLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState<string>("");
  const [activeTab, setActiveTab] = useState<"ALL" | "PICKUP" | "DROPOFF">("ALL");

  const loadData = async () => {
    if (!tripCode) return;
    setLoading(true);
    setError(null);
    try {
      const data = await driverApi.getSummary(tripCode);
      setSummary(data);
    } catch (err: any) {
      console.error("Lỗi khi tải danh sách hành khách:", err);
      setError("Không thể tải danh sách hành khách của chuyến này.");
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [tripCode]);

  // Xử lý đổi trạng thái 1 chạm (Toggle boarded)
  const handleToggle = async (ticketCode: string) => {
    if (!tripCode) return;
    try {
      const updated = await driverApi.toggleBoarded(tripCode, ticketCode);
      setSummary((prev) => {
        if (!prev) return null;
        const newPassengers = prev.passengers.map((p) =>
          p.ticketCode === ticketCode ? { ...p, boarded: updated.boarded, boardedAt: updated.boardedAt } : p
        );
        const newBoardedCount = newPassengers.filter((p) => p.boarded).length;
        return {
          ...prev,
          totalBoarded: newBoardedCount,
          passengers: newPassengers,
        };
      });
    } catch (err: any) {
      alert("Lỗi khi cập nhật trạng thái hành khách: " + err.message);
    }
  };

  // Lọc hành khách theo tìm kiếm và tab
  const filteredPassengers = useMemo(() => {
    if (!summary?.passengers) return [];
    const query = searchQuery.trim().toLowerCase();

    return summary.passengers.filter((p) => {
      const matchQuery =
        !query ||
        p.customerName.toLowerCase().includes(query) ||
        p.seatCode.toLowerCase().includes(query) ||
        p.customerPhone.includes(query) ||
        p.ticketCode.toLowerCase().includes(query);

      return matchQuery;
    });
  }, [summary, searchQuery]);

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col pb-12 font-sans antialiased">
      {/* Header riêng tài xế */}
      <DriverHeader title="Danh sách đón/trả" subtitle={`Chuyến ${tripCode}`} />

      {/* Main Container */}
      <main className="w-full max-w-xl mx-auto px-4 py-3 space-y-3.5">
        {/* Thanh công cụ: Nút quay lại & Nút chuyển sang Quét QR */}
        <div className="flex items-center justify-between">
          <Link
            to="/driver/trips"
            className="w-9 h-9 rounded-xl bg-white border border-slate-200 hover:bg-slate-100 flex items-center justify-center text-slate-700 transition-colors shadow-2xs text-decoration-none"
          >
            <ArrowLeft size={18} />
          </Link>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={loadData}
              className="w-9 h-9 rounded-xl bg-white border border-slate-200 hover:bg-slate-100 flex items-center justify-center text-slate-700 transition-colors shadow-2xs cursor-pointer"
              title="Làm mới danh sách"
            >
              <RefreshCw size={16} />
            </button>

            <Link
              to={`/driver/trips/${encodeURIComponent(tripCode || "")}/scan`}
              className="py-2 px-3 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-extrabold text-xs flex items-center gap-1.5 transition-colors text-decoration-none shadow-xs"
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
              className="bg-emerald-600 h-2.5 rounded-full transition-all duration-300"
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

        {/* Ô tìm kiếm hành khách */}
        <div className="relative">
          <Search size={16} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            placeholder="Tìm theo tên, ghế, SĐT hoặc mã vé..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="w-full pl-9 pr-4 py-2.5 rounded-xl bg-white border border-slate-200 text-xs font-medium focus:outline-none focus:border-emerald-600 transition-colors shadow-2xs"
          />
        </div>

        {/* Tabs lọc trạng thái */}
        <div className="grid grid-cols-3 gap-2 bg-slate-200/70 p-1 rounded-xl text-xs font-bold">
          <button
            type="button"
            onClick={() => setActiveTab("ALL")}
            className={`py-1.5 rounded-lg transition-all cursor-pointer ${
              activeTab === "ALL" ? "bg-white text-slate-900 shadow-2xs" : "text-slate-600 hover:text-slate-900"
            }`}
          >
            Tất cả ({summary?.totalPassengers || 0})
          </button>
          <button
            type="button"
            onClick={() => setActiveTab("PICKUP")}
            className={`py-1.5 rounded-lg transition-all cursor-pointer ${
              activeTab === "PICKUP" ? "bg-white text-slate-900 shadow-2xs" : "text-slate-600 hover:text-slate-900"
            }`}
          >
            Chờ đón ({(summary?.totalPassengers || 0) - (summary?.totalBoarded || 0)})
          </button>
          <button
            type="button"
            onClick={() => setActiveTab("DROPOFF")}
            className={`py-1.5 rounded-lg transition-all cursor-pointer ${
              activeTab === "DROPOFF" ? "bg-white text-slate-900 shadow-2xs" : "text-slate-600 hover:text-slate-900"
            }`}
          >
            Đã lên xe ({summary?.totalBoarded || 0})
          </button>
        </div>

        {/* Danh sách hành khách */}
        {loading ? (
          <div className="py-12 text-center text-slate-500 space-y-2">
            <RefreshCw size={26} className="animate-spin mx-auto text-emerald-600" />
            <p className="text-sm font-medium">Đang tải danh sách đón trả khách...</p>
          </div>
        ) : error ? (
          <div className="bg-rose-50 border border-rose-200 rounded-2xl p-5 text-center text-rose-700 space-y-2">
            <AlertCircle size={28} className="mx-auto text-rose-500" />
            <p className="text-sm font-semibold m-0">{error}</p>
          </div>
        ) : filteredPassengers.length === 0 ? (
          <div className="bg-white rounded-2xl p-8 border border-slate-200 text-center text-slate-500 space-y-2 shadow-2xs">
            <Users size={32} className="mx-auto text-slate-400" />
            <h4 className="text-sm font-bold text-slate-700 m-0">Không tìm thấy hành khách phù hợp</h4>
            <p className="text-xs text-slate-500 m-0">Thử tìm kiếm bằng từ khóa khác hoặc xóa bộ lọc.</p>
          </div>
        ) : (
          <div className="space-y-3">
            {filteredPassengers
              .filter((p) => {
                if (activeTab === "PICKUP") return !p.boarded;
                if (activeTab === "DROPOFF") return p.boarded;
                return true;
              })
              .map((passenger) => (
                <PassengerCard
                  key={passenger.ticketCode}
                  passenger={passenger}
                  onToggle={handleToggle}
                />
              ))}
          </div>
        )}
      </main>
    </div>
  );
}
