import { useEffect, useState, type ReactNode } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { ApiError } from "@/api/error";
import { bookingApi } from "@/features/customer/api/bookingApi";
import type { BookingOrder } from "@/features/customer/types/order";
import "./booking.css";

export default function PaymentResultPage({ header }: { header: ReactNode }) {
  const [params] = useSearchParams();
  return (
    <div className="booking-page">
      {header}
      <PaymentResult key={params.get("bookingId")} id={params.get("bookingId")} />
    </div>
  );
}

const results: Record<string, { title: string; message: string }> = {
  PAID: {
    title: "Thanh toán thành công",
    message: "Vé đã được phát hành. Email xác nhận sẽ được gửi tới địa chỉ bạn đã đăng ký.",
  },
  PAYMENT_REVIEW: {
    title: "Giao dịch cần đối soát",
    message:
      "Tiền được ghi nhận sau khi phiên giữ ghế kết thúc. Vui lòng liên hệ hỗ trợ để đối soát; chưa phát hành vé.",
  },
  EXPIRED: {
    title: "Phiên giữ chỗ đã hết hạn",
    message: "Ghế đã được giải phóng. Bạn có thể tìm chuyến và đặt vé lại.",
  },
  CANCELLED: {
    title: "Phiên thanh toán đã hủy",
    message: "Ghế đã được giải phóng. Bạn có thể tìm chuyến và đặt vé lại.",
  },
};

function PaymentResult({ id }: { id: string | null }) {
  const [order, setOrder] = useState<BookingOrder | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!id) return;
    const controller = new AbortController();
    const { signal } = controller;
    let timeout: number;

    async function load(bookingId: string) {
      try {
        const value = await bookingApi.order(bookingId, signal);
        if (signal.aborted) return;
        setOrder(value);
        setError("");
        if (results[value.status]) return;
      } catch (error) {
        if (signal.aborted) return;
        setError(error instanceof Error ? error.message : "Không kiểm tra được thanh toán.");
        if (error instanceof ApiError && [400, 401, 403, 404].includes(error.status ?? 0)) return;
      }
      timeout = window.setTimeout(() => void load(bookingId), 3000);
    }

    void load(id);
    return () => {
      controller.abort();
      window.clearTimeout(timeout);
    };
  }, [id]);

  const result = order ? results[order.status] : undefined;
  const issue = id ? error : "Thiếu mã đơn đặt vé.";
  return (
    <main className="fallback">
      <h1>{result?.title ?? (issue ? "Không kiểm tra được thanh toán" : "Đang kiểm tra thanh toán")}</h1>
      <p role={issue ? "alert" : "status"}>
        {issue || result?.message || "Kết quả sẽ tự cập nhật sau khi hệ thống xác nhận thanh toán."}
      </p>
      <Link to="/my-tickets">Xem vé của tôi</Link>
    </main>
  );
}
