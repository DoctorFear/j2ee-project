// Màn hình 3: Quét mã QR soát vé & Nhập vé tay (/driver/trips/:code/scan)
import React, { useCallback, useEffect, useState, useRef } from "react";
import { useParams, Link } from "react-router-dom";
import { ArrowLeft, Zap, Volume2, VolumeX, Keyboard, XCircle, Camera, Upload, FlipHorizontal2 } from "lucide-react";
import jsQR from "jsqr";
import { driverApi } from "../api/driverApi";
import { ApiError } from "@/api/error";
import type { CheckInRequest, CheckInResult, DriverTripSummary } from "../types/driver";
import { playScanBeep, decodeQrFromImage } from "../utils/qrUtils";
import { ManualCheckInModal } from "../components/ManualCheckInModal";
import { ScanResultModal } from "../components/ScanResultModal";

export default function DriverScanPage() {
  const { code: tripCode } = useParams<{ code: string }>();

  return tripCode ? <DriverScanner key={tripCode} tripCode={tripCode} /> : null;
}

function DriverScanner({ tripCode }: { tripCode: string }) {
  const [summary, setSummary] = useState<DriverTripSummary | null>(null);
  const [summaryError, setSummaryError] = useState("");
  const [flashOn, setFlashOn] = useState(false);
  const [canUseFlash, setCanUseFlash] = useState(false);
  const [soundOn, setSoundOn] = useState(true);
  const [mirrored, setMirrored] = useState(true);
  const [cameraRevision, setCameraRevision] = useState(0);
  const videoRef = useRef<HTMLVideoElement>(null);
  const trackRef = useRef<MediaStreamTrack | null>(null);
  const [cameraActive, setCameraActive] = useState(false);
  const [cameraError, setCameraError] = useState("");
  const pending = useRef(false);
  const mounted = useRef(false);
  const lastQr = useRef("");
  const fileInputRef = useRef<HTMLInputElement>(null);

  const [showManualModal, setShowManualModal] = useState(false);
  const [scanResult, setScanResult] = useState<CheckInResult | null>(null);
  const [scanError, setScanError] = useState<string | null>(null);

  useEffect(() => {
    mounted.current = true;
    const controller = new AbortController();
    const { signal } = controller;
    driverApi
      .getSummary(tripCode, signal)
      .then((value) => {
        if (!signal.aborted) setSummary(value);
      })
      .catch((error) => {
        if (!signal.aborted)
          setSummaryError(error instanceof Error ? error.message : "Không tải được tiến độ soát vé.");
      });
    return () => {
      mounted.current = false;
      controller.abort();
    };
  }, [tripCode]);

  useEffect(() => {
    const video = videoRef.current;
    let active = true;
    let stream: MediaStream | undefined;
    const stop = () => {
      stream?.getTracks().forEach((track) => track.stop());
      if (video?.srcObject === stream && video) video.srcObject = null;
    };

    async function startCamera() {
      try {
        if (!navigator.mediaDevices?.getUserMedia) throw new Error("Trình duyệt không hỗ trợ camera.");
        stream = await navigator.mediaDevices.getUserMedia({
          video: { facingMode: "environment", width: { ideal: 1280 }, height: { ideal: 720 } },
        });
        if (!active || !video) {
          stop();
          return;
        }
        video.srcObject = stream;
        await video.play();
        if (!active) return;
        const track = stream.getVideoTracks()[0];
        const capabilities = track?.getCapabilities() as (MediaTrackCapabilities & { torch?: boolean }) | undefined;
        trackRef.current = track ?? null;
        setCanUseFlash(Boolean(capabilities?.torch));
        setCameraActive(true);
      } catch (error) {
        stop();
        if (!active) return;
        const message = error instanceof Error ? error.message : "Không tìm thấy thiết bị.";
        setCameraError(
          error instanceof Error && error.name === "NotAllowedError"
            ? "Bạn chưa cấp quyền truy cập Camera cho trình duyệt."
            : `Không thể mở camera (${message}).`
        );
      }
    }

    void startCamera();
    return () => {
      active = false;
      stop();
      trackRef.current = null;
    };
  }, [cameraRevision]);

  const executeCheckIn = useCallback(
    async (param: CheckInRequest) => {
      if (pending.current || !mounted.current) return;
      pending.current = true;
      setScanError(null);
      try {
        let result: CheckInResult;
        try {
          result = await driverApi.checkIn(tripCode, param);
        } catch (error) {
          // Booking chỉ nhận dạng chuỗi QR theo token; một số ảnh cũ chứa mã vé.
          if (
            !param.qrToken ||
            !(error instanceof ApiError) ||
            error.status !== 400 ||
            error.message !== "Không tìm thấy vé với mã QR này!"
          )
            throw error;
          result = await driverApi.checkIn(tripCode, { ticketCode: param.qrToken });
        }
        if (!mounted.current) return;
        playScanBeep(soundOn);
        setScanResult(result);
        setShowManualModal(false);
        try {
          const updated = await driverApi.getSummary(tripCode);
          if (mounted.current) {
            setSummary(updated);
            setSummaryError("");
          }
        } catch {
          if (mounted.current) setSummaryError("Đã soát vé. Chưa cập nhật được tiến độ lên xe.");
        }
      } catch (error) {
        if (mounted.current) {
          setScanError(error instanceof Error ? error.message : "Không thể soát vé.");
          setShowManualModal(false);
        }
      } finally {
        pending.current = false;
      }
    },
    [soundOn, tripCode]
  );

  useEffect(() => {
    if (!cameraActive || showManualModal || scanResult) return;
    const canvas = document.createElement("canvas");
    const context = canvas.getContext("2d", { willReadFrequently: true });
    if (!context) return;
    let frame: number;
    let checkedAt = 0;

    function scanFrame(timestamp: number) {
      frame = requestAnimationFrame(scanFrame);
      const video = videoRef.current;
      if (
        !context ||
        !video ||
        video.readyState < 2 ||
        !video.videoWidth ||
        !video.videoHeight ||
        pending.current ||
        timestamp - checkedAt < 100
      )
        return;
      checkedAt = timestamp;
      const scale = Math.min(1, 800 / video.videoWidth);
      canvas.width = Math.round(video.videoWidth * scale);
      canvas.height = Math.round(video.videoHeight * scale);
      context.drawImage(video, 0, 0, canvas.width, canvas.height);
      const pixels = context.getImageData(0, 0, canvas.width, canvas.height);
      const code =
        jsQR(pixels.data, pixels.width, pixels.height, { inversionAttempts: "attemptBoth" })?.data.trim() ?? "";
      if (code && code !== lastQr.current) void executeCheckIn({ qrToken: code });
      lastQr.current = code;
    }

    frame = requestAnimationFrame(scanFrame);
    return () => cancelAnimationFrame(frame);
  }, [cameraActive, executeCheckIn, scanResult, showManualModal]);

  async function toggleFlash() {
    const track = trackRef.current;
    if (!track || !canUseFlash) return;
    const torch = !flashOn;
    try {
      const constraints: MediaTrackConstraintSet & { torch: boolean } = { torch };
      await track.applyConstraints({ advanced: [constraints] });
      if (mounted.current) setFlashOn(torch);
    } catch {
      if (mounted.current) setScanError("Không bật hoặc tắt được đèn camera.");
    }
  }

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
    if (!file || pending.current) return;

    setScanError(null);
    const reader = new FileReader();
    reader.onerror = () => {
      if (mounted.current) setScanError("Không đọc được tệp ảnh.");
    };
    reader.onload = () => {
      if (!mounted.current || typeof reader.result !== "string") return;
      const img = new Image();
      img.onload = () => {
        if (!mounted.current) return;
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
      img.src = reader.result;
    };
    reader.readAsDataURL(file);

    if (fileInputRef.current) fileInputRef.current.value = "";
  };

  return (
    <div className="min-h-screen bg-slate-900 flex justify-center font-sans select-none">
      <div className="w-full max-w-[500px] min-h-screen bg-slate-950 text-white flex flex-col overflow-hidden sm:shadow-2xl sm:border-x sm:border-slate-800">
      {/* Top Bar */}
      <header className="z-20 flex items-center justify-between gap-2 border-b border-slate-800 bg-slate-900/80 p-4 backdrop-blur-md">
        <Link
          to={`/driver/trips/${encodeURIComponent(tripCode)}/passengers`}
          aria-label="Quay lại danh sách hành khách"
          className="flex size-10 shrink-0 items-center justify-center rounded-full bg-slate-800 text-slate-300 transition-colors hover:bg-slate-700"
        >
          <ArrowLeft size={20} />
        </Link>

        <div className="min-w-0 text-center">
          <div className="text-xs text-emerald-400 font-bold uppercase tracking-wider">Soát vé điện tử</div>
          <h1 className="m-0 break-words text-sm font-extrabold text-white">Chuyến {tripCode}</h1>
        </div>

        <div className="flex shrink-0 items-center gap-2">
          <button
            type="button"
            onClick={() => void toggleFlash()}
            disabled={!canUseFlash}
            aria-label="Bật hoặc tắt đèn flash"
            aria-pressed={flashOn}
            className={`flex size-10 items-center justify-center rounded-full transition-colors disabled:opacity-50 ${
              flashOn ? "bg-amber-400 text-slate-950 font-bold" : "bg-slate-800 text-slate-300 hover:bg-slate-700"
            }`}
            title="Bật/Tắt Flash"
          >
            <Zap size={18} />
          </button>

          <button
            type="button"
            onClick={() => setMirrored((prev) => !prev)}
            aria-label="Lật gương camera"
            aria-pressed={mirrored}
            className={`w-10 h-10 rounded-full flex items-center justify-center transition-colors cursor-pointer ${
              mirrored ? "bg-slate-800 text-emerald-400" : "bg-slate-800 text-slate-400 hover:bg-slate-700"
            }`}
            title="Lật gương camera"
          >
            <FlipHorizontal2 size={18} />
          </button>

          <button
            type="button"
            onClick={() => setSoundOn(!soundOn)}
            aria-pressed={soundOn}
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
      <main className="flex-1 flex flex-col items-center justify-center p-4 sm:p-6 relative">
        <div className="text-center mb-5 space-y-1">
          <p className="text-xs text-slate-200 font-semibold m-0">Hướng camera vào mã QR vé điện tử của hành khách</p>
          <p className="text-[11px] text-emerald-400 m-0">Hệ thống đang tự động nhận diện QR thời gian thực...</p>
        </div>

        {/* Khung ngắm Camera kèm video stream thật */}
        <div className="relative w-full max-w-72 aspect-square sm:max-w-80 rounded-3xl border-2 border-emerald-500/60 bg-emerald-950/40 overflow-hidden flex items-center justify-center shadow-[0_0_50px_rgba(16,185,129,0.2)]">
          <video
            ref={videoRef}
            playsInline
            autoPlay
            muted
            className={`w-full h-full object-cover transition-opacity duration-300 ${
              mirrored ? "-scale-x-100" : ""
            } ${cameraActive ? "opacity-100" : "opacity-0"}`}
          />

          {!cameraActive && (
            <div className="absolute inset-0 flex flex-col items-center justify-center p-4 text-center space-y-2 bg-slate-900/90">
              <Camera size={40} className="text-slate-500 animate-pulse" />
              <p className="text-xs text-slate-400">{cameraError || "Đang kết nối Camera..."}</p>
              {cameraError && (
                <button
                  type="button"
                  onClick={() => {
                    setCameraError("");
                    setCameraRevision((value) => value + 1);
                  }}
                  className="px-3 py-1.5 rounded-lg bg-emerald-700 hover:bg-emerald-800 text-white text-xs font-bold transition-colors cursor-pointer"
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
        <div className="flex flex-wrap justify-center items-center gap-2.5 mt-5">
          <input type="file" ref={fileInputRef} accept="image/*" onChange={handleFileUpload} className="hidden" />

          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            className="py-2 px-3.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-200 text-xs font-bold flex items-center gap-1.5 transition-colors cursor-pointer border border-slate-700 shadow-sm"
          >
            <Upload size={14} className="text-emerald-400" /> Tải ảnh QR lên
          </button>

          {import.meta.env.DEV && (
            <button
              type="button"
              onClick={handleSimulatedScan}
              className="py-2 px-3.5 rounded-xl bg-slate-800/80 hover:bg-slate-700 text-slate-300 text-xs font-semibold flex items-center gap-1.5 transition-colors cursor-pointer border border-slate-700/60"
              title="Duyệt thử 1 vé chưa lên xe để test nhanh"
            >
              <Zap size={14} className="text-amber-400" /> Giả lập duyệt 1 vé
            </button>
          )}
        </div>

        {/* Lỗi quét nếu có */}
        {scanError && (
          <div
            role="alert"
            className="mt-4 p-3 px-4 rounded-xl bg-rose-950/80 border border-rose-600/60 text-rose-200 text-xs font-semibold flex items-center gap-2 animate-in fade-in max-w-sm text-center"
          >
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
              {summary?.totalBoarded ?? "—"} / {summary?.totalPassengers ?? "—"}{" "}
              <span className="text-xs text-slate-400 font-bold">khách</span>
            </div>
          </div>

          <button
            type="button"
            onClick={() => setShowManualModal(true)}
            className="py-2.5 px-4 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-xs flex items-center gap-2 transition-colors cursor-pointer shadow-xs"
          >
            <Keyboard size={16} /> Nhập vé tay / SĐT
          </button>
        </div>
        {summaryError && (
          <p role="status" className="text-xs text-slate-300">
            {summaryError}
          </p>
        )}
      </footer>

      {/* Modal nhập vé tay */}
      <ManualCheckInModal
        isOpen={showManualModal && !scanResult}
        onClose={() => setShowManualModal(false)}
        onSubmit={executeCheckIn}
      />

      {/* Popup kết quả soát vé */}
      <ScanResultModal result={scanResult} onClose={() => setScanResult(null)} />
      </div>
    </div>
  );
}
