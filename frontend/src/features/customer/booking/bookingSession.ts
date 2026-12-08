// Lưu và khôi phục đường dẫn đặt vé sau khi đăng nhập
type BookingSelection = {
  code?: string;
  path?: string;
  origin?: string;
  destination?: string;
};

// Đọc lựa chọn đã lưu và loại bỏ dữ liệu không đúng định dạng
export function readBookingSelection(): BookingSelection | null {
  try {
    const value: unknown = JSON.parse(sessionStorage.getItem("futa-booking-selection") || "null");
    if (!value || typeof value !== "object" || !("code" in value) || typeof value.code !== "string") return null;
    return {
      code: value.code,
      path: "path" in value && typeof value.path === "string" ? value.path : undefined,
      origin: "origin" in value && typeof value.origin === "string" ? value.origin : undefined,
      destination: "destination" in value && typeof value.destination === "string" ? value.destination : undefined,
    };
  } catch {
    sessionStorage.removeItem("futa-booking-selection");
    return null;
  }
}

// Chỉ khôi phục đường dẫn đặt vé nội bộ của ứng dụng
export function bookingReturnPath(value: BookingSelection | null): string | null {
  if (!value?.code) return null;
  const path = `/trips/${encodeURIComponent(value.code)}/book`;
  if (value.path?.split(/[?#]/, 1)[0] === path && !/[\r\n\t\\]/.test(value.path)) return value.path;
  return `${path}?origin=${encodeURIComponent(value.origin || "")}&destination=${encodeURIComponent(value.destination || "")}`;
}
