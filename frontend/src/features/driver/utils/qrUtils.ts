// Tiện ích giải mã mã QR đa tầng và âm thanh phản hồi soát vé
import jsQR from "jsqr";

/**
 * Phát âm thanh bíp khi nhận diện hoặc soát vé thành công
 */
export function playScanBeep(enabled = true): void {
  if (!enabled) return;
  try {
    const AudioContextClass =
      window.AudioContext || (window as Window & { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
    if (!AudioContextClass) return;
    const ctx = new AudioContextClass();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = "sine";
    osc.frequency.setValueAtTime(880, ctx.currentTime); // Note A5 (880Hz)
    gain.gain.setValueAtTime(0.2, ctx.currentTime);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.onended = () => {
      void ctx.close().catch(() => {});
    };
    void ctx
      .resume()
      .then(() => {
        osc.start();
        osc.stop(ctx.currentTime + 0.15);
      })
      .catch(() => ctx.close().catch(() => {}));
  } catch {
    // Trình duyệt có thể chặn âm thanh nếu chưa có tương tác từ người dùng
  }
}

/**
 * Thuật toán nhận diện mã QR thông minh đa lớp từ đối tượng ảnh tĩnh
 * - Lớp 1: Quét với kích thước ảnh gốc
 * - Lớp 2: Downscale ảnh nếu độ phân giải quá cao (>1000px) để jsQR tìm kiếm mẫu dễ hơn
 * - Lớp 3: Crop 70% vùng trung tâm (nơi đặt mã QR trong ảnh chụp màn hình vé)
 */
export function decodeQrFromImage(img: HTMLImageElement): string | null {
  const canvas = document.createElement("canvas");
  const ctx = canvas.getContext("2d", { willReadFrequently: true });
  if (!ctx) return null;

  // Lớp 1: Thử quét với kích thước ảnh gốc
  canvas.width = img.width;
  canvas.height = img.height;
  ctx.drawImage(img, 0, 0);
  let imgData = ctx.getImageData(0, 0, canvas.width, canvas.height);
  let code = jsQR(imgData.data, imgData.width, imgData.height, {
    inversionAttempts: "attemptBoth",
  });
  if (code && code.data && code.data.trim()) return code.data.trim();

  // Lớp 2: Nếu ảnh độ phân giải cao (> 1000px), thu nhỏ lại để jsQR nhận diện chuẩn xác hơn
  const maxDim = Math.max(img.width, img.height);
  if (maxDim > 1000) {
    const scale = 1000 / maxDim;
    canvas.width = Math.round(img.width * scale);
    canvas.height = Math.round(img.height * scale);
    ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
    imgData = ctx.getImageData(0, 0, canvas.width, canvas.height);
    code = jsQR(imgData.data, canvas.width, canvas.height, {
      inversionAttempts: "attemptBoth",
    });
    if (code && code.data && code.data.trim()) return code.data.trim();
  }

  // Lớp 3: Crop vùng trung tâm 70% (nơi chứa mã QR của ảnh chụp màn hình vé)
  const cropW = Math.round(img.width * 0.7);
  const cropH = Math.round(img.height * 0.7);
  const startX = Math.round((img.width - cropW) / 2);
  const startY = Math.round((img.height - cropH) / 2);
  canvas.width = cropW;
  canvas.height = cropH;
  ctx.drawImage(img, startX, startY, cropW, cropH, 0, 0, cropW, cropH);
  imgData = ctx.getImageData(0, 0, cropW, cropH);
  code = jsQR(imgData.data, cropW, cropH, {
    inversionAttempts: "attemptBoth",
  });
  if (code && code.data && code.data.trim()) return code.data.trim();

  return null;
}
