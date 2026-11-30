// Màn hình 3: Quét mã QR soát vé & Nhập vé tay (/driver/trips/:code/scan)
import React, { useEffect, useState, useRef } from "react";
import "@/features/driver/driver.css";
import { useParams, Link } from "react-router-dom";
import {
  ArrowLeft,
  Zap,
  Volume2,
  VolumeX,
  Keyboard,
  XCircle,
  Camera,
  Upload,
} from "lucide-react";
import jsQR from "jsqr";
import { driverApi } from "../api/driverApi";
import type { CheckInResult, DriverTripSummary } from "../types/driver";
import { playScanBeep, decodeQrFromImage } from "../utils/qrUtils";
import { ManualCheckInModal } from "../components/ManualCheckInModal";
import { ScanResultModal } from "../components/ScanResultModal";

export default function DriverScanPage() {
  const { code: tripCode } = useParams<{ code: string }>();

  const [summary, setSummary] = useState<DriverTripSummary | null>(null);
  const [flashOn, setFlashOn] = useState<boolean>(false);
  const [soundOn, setSoundOn] = useState<boolean>(true);

  // Quản lý Camera stream
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const [cameraActive, setCameraActive] = useState<boolean>(false);
  const [cameraError, setCameraError] = useState<string | null>(null);
  const isScanningRef = useRef<boolean>(false);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  // Quản lý Modal & Kết quả soát vé
  const [showManualModal, setShowManualModal] = useState<boolean>(false);
  const [scanResult, setScanResult] = useState<CheckInResult | null>(null);
  const [scanError, setScanError] = useState<string | null>(null);

  const loadSummary = async () => {
    if (!tripCode) return;
    try {
      const data = await driverApi.getSummary(tripCode);
      setSummary(data);
    } catch (err) {
      console.error("Lỗi khi tải tóm tắt chuyến:", err);
    }
  };

  useEffect(() => {
    loadSummary();
  }, [tripCode]);

  // Khởi động Camera thật từ Webcam / Camera thiết bị
  const startCamera = async () => {
    setCameraError(null);
    try {
      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        throw new Error("Trình duyệt không hỗ trợ API Camera.");
      }
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: "environment", width: { ideal: 1280 }, height: { ideal: 720 } },
      });
      streamRef.current = stream;
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
        videoRef.current.muted = true;
        await videoRef.current.play();
        setCameraActive(true);
      }
    } catch (err: any) {
      console.warn("Không thể bật camera:", err);
      if (err.name === "NotAllowedError" || err.name === "PermissionDeniedError") {
        setCameraError("Bạn chưa cấp quyền truy cập Camera cho trình duyệt.");
      } else {
        setCameraError("Không thể mở camera (" + (err.message || "Thiết bị bận") + ").");
      }
    }
  };

  const stopCamera = () => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    setCameraActive(false);
  };

  useEffect(() => {
    startCamera();
    return () => {
      stopCamera();
    };
  }, []);

  // Xử lý Check-in chung
  const executeCheckIn = async (param: { ticketCode?: string; qrToken?: string; last4Phone?: string }) => {
    if (!tripCode) return;
    setScanError(null);
    setScanResult(null);

    try {
      let res: CheckInResult;
      try {
        res = await driverApi.checkIn(tripCode, param);
      } catch (err: any) {
        if (param.qrToken) {
          // Thử lại với ticketCode nếu chuỗi quét được là mã vé
          res = await driverApi.checkIn(tripCode, { ticketCode: param.qrToken });
        } else {
          throw err;
        }
      }
      playScanBeep(soundOn);
      setScanResult(res);
      await loadSummary();
    } catch (err: any) {
      const msg = err.response?.data?.message || err.message || "Vé không hợp lệ hoặc đã được sử dụng!";
      setScanError(msg);
    }
  };

  // Vòng lặp nhận diện mã QR thời gian thực bằng jsQR
  useEffect(() => {
    if (!cameraActive) return;

    const canvas = document.createElement("canvas");
    const ctx = canvas.getContext("2d", { willReadFrequently: true });
    let animationFrameId: number;
    let lastScanTime = 0;

    const scanFrame = async (timestamp: number) => {
      // Quét mỗi 100ms để giữ hiệu năng nhẹ nhàng và UI mượt 60fps
      if (timestamp - lastScanTime >= 100) {
        lastScanTime = timestamp;

        if (videoRef.current && videoRef.current.readyState >= 2 && !isScanningRef.current) {
          const video = videoRef.current;
          if (video.videoWidth > 0 && video.videoHeight > 0) {
            const maxW = 800;
            const scale = video.videoWidth > maxW ? maxW / video.videoWidth : 1;
            canvas.width = Math.round(video.videoWidth * scale);
            canvas.height = Math.round(video.videoHeight * scale);

            if (ctx) {
              ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
              const imageData = ctx.getImageData(0, 0, canvas.width, canvas.height);
              const code = jsQR(imageData.data, imageData.width, imageData.height, {
                inversionAttempts: "attemptBoth",
              });

              if (code && code.data && code.data.trim()) {
                const raw = code.data.trim();
                isScanningRef.current = true;
                await executeCheckIn({ qrToken: raw });
                setTimeout(() => {
                  isScanningRef.current = false;
                }, 2500);
              }
            }
          }
        }
      }
      animationFrameId = requestAnimationFrame(scanFrame);
    };

    animationFrameId = requestAnimationFrame(scanFrame);

    return () => {
      cancelAnimationFrame(animationFrameId);
    };
  }, [cameraActive, tripCode, soundOn]);

  // Giả lập quét 1 vé chưa lên xe để test nhanh
  const handleSimulatedScan = () => {
    if (!summary?.passengers || summary.passengers.length === 0) {
      setScanError("Chuyến xe này chưa có vé nào để soát thử!");
      return;
    }
    const pending = summary.passengers.find((p) => !p.boarded);
    if (!pending) {
      setScanError("Tất cả hành khách của chuyến này đều đã được soát vé!");
      return;
    }
    executeCheckIn({ ticketCode: pending.ticketCode });
  };

  // Quét mã QR từ file ảnh người dùng tải lên
  const handleFileUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;

    setScanError(null);
    const reader = new FileReader();
    reader.onload = (event) => {
      const img = new Image();
      img.onload = () => {
        const decoded = decodeQrFromImage(img);
        if (decoded) {
          executeCheckIn({ qrToken: decoded });
        } else {
          setScanError("Không tìm thấy mã QR trong bức ảnh này! Vui lòng chọn ảnh chụp rõ nét hơn.");
        }
      };
      img.onerror = () => {
        setScanError("Tệp ảnh không hợp lệ.");
      };
      img.src = event.target?.result as string;
    };
    reader.readAsDataURL(file);

    if (fileInputRef.current) fileInputRef.current.value = "";
  };

  return (
    <div className="min-h-screen bg-slate-950 text-white flex flex-col font-sans select-none overflow-hidden">
      {/* Top Bar */}
      <header className="p-4 flex items-center justify-between border-b border-slate-800 bg-slate-900/80 backdrop-blur-md z-20">
        <Link
          to={`/driver/trips/${encodeURIComponent(tripCode || "")}/passengers`}
          className="w-10 h-10 rounded-full bg-slate-800 hover:bg-slate-700 flex items-center justify-center text-slate-300 transition-colors text-decoration-none"
        >
          <ArrowLeft size={20} />
        </Link>

        <div className="text-center">
          <div className="text-xs text-orange-400 font-bold uppercase tracking-wider">Soát vé điện tử</div>
          <h2 className="text-sm font-extrabold text-white m-0">Chuyến {tripCode}</h2>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setFlashOn(!flashOn)}
            className={`w-10 h-10 rounded-full flex items-center justify-center transition-colors cursor-pointer ${
              flashOn ? "bg-amber-400 text-slate-950 font-bold" : "bg-slate-800 text-slate-300 hover:bg-slate-700"
            }`}
            title="Bật/Tắt Flash"
          >
            <Zap size={18} />
          </button>

          <button
            type="button"
            onClick={() => setSoundOn(!soundOn)}
            className={`w-10 h-10 rounded-full flex items-center justify-center transition-colors cursor-pointer ${
              soundOn ? "bg-slate-800 text-emerald-400" : "bg-slate-800 text-slate-500"
            }`}
            title="Âm thanh"
          >
            {soundOn ? <Volume2 size={18} /> : <VolumeX size={18} />}
          </button>
        </div>
      </header>

      {/* Camera Viewfinder Area */}
      <main className="flex-1 flex flex-col items-center justify-center p-6 relative">
        <div className="text-center mb-5 space-y-1">
          <p className="text-xs text-slate-200 font-semibold m-0">Hướng camera vào mã QR vé điện tử của hành khách</p>
          <p className="text-[11px] text-emerald-400 m-0">Hệ thống đang tự động nhận diện QR thời gian thực...</p>
        </div>

        {/* Khung ngắm Camera kèm video stream thật */}
        <div className="relative w-72 h-72 sm:w-80 sm:h-80 rounded-3xl border-2 border-emerald-500/60 bg-emerald-950/40 overflow-hidden flex items-center justify-center shadow-[0_0_50px_rgba(16,185,129,0.2)]">
          <video
            ref={videoRef}
            playsInline
            autoPlay
            muted
            className={`w-full h-full object-cover transition-opacity duration-300 ${
              cameraActive ? "opacity-100" : "opacity-0"
            }`}
          />

          {!cameraActive && (
            <div className="absolute inset-0 flex flex-col items-center justify-center p-4 text-center space-y-2 bg-slate-900/90">
              <Camera size={40} className="text-slate-500 animate-pulse" />
              <p className="text-xs text-slate-400">{cameraError || "Đang kết nối Camera..."}</p>
              {cameraError && (
                <button
                  type="button"
                  onClick={startCamera}
                  className="px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold transition-colors cursor-pointer"
                >
                  Thử lại bật Camera
                </button>
              )}
            </div>
          )}

          {/* 4 Góc bo bảo vệ của khung ngắm */}
          <div className="absolute top-3 left-3 w-6 h-6 border-t-4 border-l-4 border-emerald-400 rounded-tl-lg pointer-events-none"></div>
          <div className="absolute top-3 right-3 w-6 h-6 border-t-4 border-r-4 border-emerald-400 rounded-tr-lg pointer-events-none"></div>
          <div className="absolute bottom-3 left-3 w-6 h-6 border-b-4 border-l-4 border-emerald-400 rounded-bl-lg pointer-events-none"></div>
          <div className="absolute bottom-3 right-3 w-6 h-6 border-b-4 border-r-4 border-emerald-400 rounded-br-lg pointer-events-none"></div>

          {/* Tia laser quét */}
          {cameraActive && (
            <div className="absolute left-4 right-4 h-0.5 bg-gradient-to-r from-transparent via-emerald-400 to-transparent shadow-[0_0_12px_#34d399] animate-pulse pointer-events-none"></div>
          )}
        </div>

        {/* Nút bổ trợ: Tải ảnh QR & Giả lập duyệt */}
        <div className="flex items-center gap-2.5 mt-5">
          <input
            type="file"
            ref={fileInputRef}
            accept="image/*"
            onChange={handleFileUpload}
            className="hidden"
          />

          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            className="py-2 px-3.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-200 text-xs font-bold flex items-center gap-1.5 transition-colors cursor-pointer border border-slate-700 shadow-sm"
          >
            <Upload size={14} className="text-emerald-400" /> Tải ảnh QR lên
          </button>

          <button
            type="button"
            onClick={handleSimulatedScan}
            className="py-2 px-3.5 rounded-xl bg-slate-800/80 hover:bg-slate-700 text-slate-300 text-xs font-semibold flex items-center gap-1.5 transition-colors cursor-pointer border border-slate-700/60"
            title="Duyệt thử 1 vé chưa lên xe để test nhanh"
          >
            <Zap size={14} className="text-amber-400" /> Giả lập duyệt 1 vé
          </button>
        </div>

        {/* Lỗi quét nếu có */}
        {scanError && (
          <div className="mt-4 p-3 px-4 rounded-xl bg-rose-950/80 border border-rose-600/60 text-rose-200 text-xs font-semibold flex items-center gap-2 animate-in fade-in max-w-sm text-center">
            <XCircle size={18} className="text-rose-400 shrink-0" />
            <span>{scanError}</span>
          </div>
        )}
      </main>

      {/* Footer Controls */}
      <footer className="p-5 border-t border-slate-800 bg-slate-900/90 space-y-3 z-20">
        <div className="flex items-center justify-between">
          <div>
            <div className="text-[11px] font-bold text-slate-400 uppercase">Tiến độ lên xe</div>
            <div className="text-lg font-black text-white">
              {summary?.totalBoarded || 0} / {summary?.totalPassengers || 0}{" "}
              <span className="text-xs text-slate-400 font-bold">khách</span>
            </div>
          </div>

          <button
            type="button"
            onClick={() => setShowManualModal(true)}
            className="py-2.5 px-4 rounded-xl bg-orange-600 hover:bg-orange-700 text-white font-bold text-xs flex items-center gap-2 transition-colors cursor-pointer shadow-xs"
          >
            <Keyboard size={16} /> Nhập vé tay / SĐT
          </button>
        </div>
      </footer>

      {/* Modal nhập vé tay */}
      <ManualCheckInModal
        isOpen={showManualModal}
        onClose={() => setShowManualModal(false)}
        onSubmit={executeCheckIn}
      />

      {/* Popup kết quả soát vé */}
      <ScanResultModal
        result={scanResult}
        onClose={() => setScanResult(null)}
      />
    </div>
  );
}
