// Bảng tổng kết ghế, giá vé và phương thức thanh toán
import { CircleCheck, LockKeyhole, Wallet } from "lucide-react";
import type { Trip } from "@/features/customer/types/trip";
import { vehicle } from "@/features/customer/model/trip";
import { dateTime, money } from "@/lib/format";
// Tổng hợp số ghế và tiền thanh toán từ chặng đang chọn
export default function PriceSummary({
  trip,
  pickupAt,
  selected,
  price,
  disabled,
  onPay,
  error,
  retryRestore,
}: {
  trip: Trip;
  pickupAt: string | null;
  selected: string[];
  price: number;
  disabled: boolean;
  onPay: () => void;
  error: string;
  retryRestore?: () => void;
}) {
  const total = selected.length * price;
  return (
    <div className="summary-card">
      <div className="summary-header">
        <span>Thông tin chuyến đi</span>
        <span className="vehicle-summary">
          <CircleCheck size={14} />
          {vehicle(trip).name}
        </span>
      </div>
      <div className="summary-item">
        <span className="label">Tuyến xe</span>
        <span className="val">{trip.routeName}</span>
      </div>
      <div className="summary-item">
        <span className="label">Thời gian đón khách</span>
        <span className="val">{pickupAt ? dateTime(pickupAt) : "—"}</span>
      </div>
      <div className="summary-item">
        <span className="label">Số lượng ghế</span>
        <span className="val">{selected.length} Ghế</span>
      </div>
      <div className="summary-item">
        <span className="label">Số ghế</span>
        <div className="seats-tag-list">
          {selected.length ? (
            [...selected].sort().map((s) => (
              <span className="seat-tag" key={s}>
                {s}
              </span>
            ))
          ) : (
            <span className="no-seats">Chưa chọn ghế</span>
          )}
        </div>
      </div>
      <div className="divider" />
      <div className="payment-title">
        <Wallet size={16} />
        Phương thức thanh toán
      </div>
      <div className="qr-pay-box">
        <div className="qr-logo-img">M</div>
        <div className="qr-info">
          <h4>Chuyển khoản VietQR (PayOS)</h4>
          <p>Quét mã QR qua App Ngân hàng hoặc Ví điện tử 24/7</p>
        </div>
      </div>
      <div className="divider" />
      <div className="summary-item">
        <span className="label">Giá vé lượt đi</span>
        <span className="val">{money(total)}</span>
      </div>
      <div className="summary-item">
        <span className="label">Phí thanh toán</span>
        <span className="val">{money(0)}</span>
      </div>
      <div className="total-row">
        <span className="total-label">Tổng tiền</span>
        <span className="total-price">{money(total)}</span>
      </div>
      <button className="btn-checkout" disabled={disabled} onClick={onPay}>
        <LockKeyhole size={16} />
        Thanh toán ngay
      </button>
      {retryRestore && (
        <button type="button" className="btn-checkout" onClick={retryRestore}>
          Thử khôi phục phiên giữ chỗ
        </button>
      )}
      {error && (
        <p role="alert" className="form-error">
          {error}
        </p>
      )}
    </div>
  );
}
