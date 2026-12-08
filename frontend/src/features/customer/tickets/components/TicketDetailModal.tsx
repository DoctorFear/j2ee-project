// Hộp thoại thông tin vé điện tử
import { Banknote, BusFront, Info, LocateFixed, MapPin, Receipt, TriangleAlert, UserRound, X } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { bookingApi, type CustomerTicket } from "@/features/customer/api/bookingApi";
import type { RefundStatus } from "@/features/customer/types/order";
import Modal from "@/features/customer/components/Modal";
import type { Trip } from "@/features/customer/types/trip";
import { station } from "@/features/customer/model/trip";
import { ticketJourneyLabel, tripStatusNotice } from "@/features/customer/model/ticket";
import { dateTime, money } from "@/lib/format";

const paymentStatusLabels: Record<string, string> = {
  SUCCESS: "Đã thanh toán",
  PENDING: "Chờ thanh toán",
  FAILED: "Thanh toán thất bại",
  REVIEW_REQUIRED: "Cần đối soát",
  CANCELLED: "Đã hủy thanh toán",
  EXPIRED: "Đã hết hạn thanh toán",
};
const paymentMethodLabels: Record<CustomerTicket["paymentMethod"], string> = {
  PAYOS: "VietQR / PayOS",
  MOMO: "MoMo",
  SIMULATED: "Thanh toán giả lập",
  SEED: "Dữ liệu mẫu",
  UNKNOWN: "Chưa xác định",
};

// Hiển thị hành khách, điểm đón trả và các khoản thanh toán
export default function TicketDetailModal({
  ticket,
  trip,
  now,
  onClose,
}: {
  ticket: CustomerTicket;
  trip: Trip;
  now: number;
  onClose: () => void;
}) {
  const [refund, setRefund] = useState<RefundStatus | null>(null);
  const [refundError, setRefundError] = useState("");
  const [busy, setBusy] = useState(false);
  const simulatedPayment = ticket.paymentMethod === "SIMULATED";
  const pending = useRef(false);
  const revision = useRef(0);
  const refundSettled = refund?.status === "SUCCESS";

  useEffect(() => {
    if (refundSettled) return;
    const controller = new AbortController();
    const { signal } = controller;
    let timeout: number;
    async function load() {
      const startedAt = revision.current;
      try {
        if (pending.current) return;
        const value = await bookingApi.refund(ticket.code, signal);
        if (signal.aborted || startedAt !== revision.current) return;
        setRefund(value);
        setRefundError("");
      } catch (error) {
        if (!signal.aborted && startedAt === revision.current) {
          setRefundError(error instanceof Error ? error.message : "Không tải được trạng thái hoàn vé.");
        }
      } finally {
        if (!signal.aborted) timeout = window.setTimeout(() => void load(), 5000);
      }
    }
    void load();
    return () => {
      controller.abort();
      window.clearTimeout(timeout);
    };
  }, [refundSettled, ticket.code]);
  // Gửi yêu cầu hủy vé khi còn đủ năm tiếng trước giờ xe chạy
  async function cancel() {
    if (pending.current) return;
    const message = simulatedPayment ? "Hủy vé và hoàn tiền mô phỏng?" : "Gửi yêu cầu hủy vé và hoàn tiền để đối soát?";
    if (!window.confirm(message)) return;
    pending.current = true;
    revision.current += 1;
    setBusy(true);
    setRefundError("");
    try {
      setRefund(await bookingApi.cancel(ticket.code));
    } catch (error) {
      setRefundError(error instanceof Error ? error.message : "Không hủy được vé.");
    } finally {
      pending.current = false;
      setBusy(false);
    }
  }
  const canCancel = Date.parse(trip.departureAt) - now >= 5 * 3600000;
  const statusNotice = tripStatusNotice(ticket);
  const pickupTime = dateTime(new Date(Date.parse(ticket.estimatedPickupAt ?? ticket.pickupAt) - 900000).toISOString());
  return (
    <Modal
      title="Thông tin chi tiết vé"
      className="ticket-detail-modal"
      onClose={onClose}
      header={
        <div className="modal-top">
          <h3>
            <Info size={19} />
            Thông tin chi tiết vé
          </h3>
          <button className="btn-close-modal" aria-label="Đóng" onClick={onClose}>
            <X size={20} />
          </button>
        </div>
      }
    >
      <div className="modal-body">
        <div className="trip-banner-head">
          <div>
            <span className="ticket-code-label">MÃ VÉ</span>
            <span className="tb-code">{ticket.code}</span>
          </div>
          <span className="tb-status">{ticketJourneyLabel(ticket)}</span>
        </div>
        <div className="detail-card-block">
          <div className="block-header-title">
            <UserRound size={17} />
            Thông tin hành khách
          </div>
          <div className="info-grid-2">
            <div className="info-cell">
              <span className="c-label">Họ &amp; tên</span>
              <span className="c-val">{ticket.passenger.name}</span>
            </div>
            <div className="info-cell">
              <span className="c-label">Số điện thoại</span>
              <span className="c-val">{ticket.passenger.phone}</span>
            </div>
            <div className="info-cell full-width">
              <span className="c-label">Email</span>
              <span className="c-val">{ticket.passenger.email}</span>
            </div>
          </div>
          <div className="spam-notice-box">
            <TriangleAlert size={15} />
            Quý khách vui lòng kiểm tra thêm thư rác/Spam trong trường hợp chưa thấy email thông tin Vé ở Hộp thư đến.
          </div>
        </div>
        <div className="detail-card-block">
          <div className="block-header-title">
            <BusFront size={17} />
            Thông tin lượt đi
          </div>
          {statusNotice && <p>{statusNotice}</p>}
          <div className="info-grid-2">
            <div className="info-cell">
              <span className="c-label">Tuyến xe</span>
              <span className="c-val">{trip.routeName}</span>
            </div>
            <div className="info-cell">
              <span className="c-label">Giờ đón theo lịch</span>
              <span className="c-val">{dateTime(ticket.pickupAt)}</span>
            </div>
            <div className="info-cell">
              <span className="c-label">Số lượng vé</span>
              <span className="c-val">1 vé</span>
            </div>
            <div className="info-cell">
              <span className="c-label">Vị trí ghế</span>
              <span className="c-val highlight">{ticket.seatCode}</span>
            </div>
          </div>
          {[true, false].map((pickup) => {
            const stationId = pickup ? ticket.originId : ticket.destinationId;
            const order = pickup ? ticket.pickupStopOrder : ticket.dropOffStopOrder;
            const stop = trip.stops.find((item) => item.order === order && item.stationId === stationId);
            const point = station(stationId, trip);
            const plannedAt = pickup ? ticket.pickupAt : ticket.arrivalAt;
            const estimatedAt = pickup ? ticket.estimatedPickupAt : ticket.estimatedDropOffAt;
            return (
              <div className="stop-point-row" key={String(pickup)}>
                <div className="stop-point-tag">
                  {pickup ? <MapPin size={15} /> : <LocateFixed size={15} />} {pickup ? "Điểm lên xe" : "Điểm xuống xe"}
                </div>
                <div className="stop-station-name">{point.name}</div>
                <div className="stop-station-addr">{stop?.address ?? point.address}</div>
                {estimatedAt && Date.parse(estimatedAt) !== Date.parse(plannedAt) && (
                  <div className="pickup-time">
                    {pickup ? "Giờ đón ước tính" : "Giờ trả ước tính"} <b>{dateTime(estimatedAt)}</b>
                  </div>
                )}
                {pickup && (
                  <>
                    <div className="pickup-time">
                      Thời gian có mặt: <b>{pickupTime}</b>
                    </div>
                    <div className="stop-alert-box">
                      Quý khách vui lòng có mặt tại Bến xe/VP {station(ticket.originId, trip).name} trước{" "}
                      <b>{pickupTime}</b> để kiểm tra thông tin trước khi lên xe!
                    </div>
                  </>
                )}
              </div>
            );
          })}
        </div>
        <div className="detail-card-block">
          <div className="block-header-title">
            <Receipt size={17} />
            Chi tiết thanh toán
          </div>
          <div className="price-calc-row">
            <span>Giá vé</span>
            <span className="p-val">{money(ticket.fare)}</span>
          </div>
          <div className="price-calc-row">
            <span>Phí thanh toán</span>
            <span className="p-val">{money(ticket.fee)}</span>
          </div>
          <div className="price-calc-row">
            <span>Thanh toán với</span>
            <span className="p-val">
              <Banknote size={14} />
              {paymentMethodLabels[ticket.paymentMethod]}
            </span>
          </div>
          <div className="price-calc-row">
            <span>Trạng thái thanh toán</span>
            <span className="p-val">{paymentStatusLabels[ticket.paymentStatus] ?? "Chưa xác định"}</span>
          </div>
          {(refund || (ticket.status === "PAID" && ticket.tripStatusVerified && ticket.tripStatus === "SCHEDULED")) && (
            <div className="price-calc-row">
              <span>Hủy và hoàn vé</span>
              {refund ? (
                <span className="p-val">
                  {refund.status === "SUCCESS"
                    ? simulatedPayment
                      ? "Đã hoàn tiền mô phỏng"
                      : "Đã hoàn tiền"
                    : refund.status === "REVIEW_REQUIRED"
                      ? "Cần đối soát hoàn tiền. Vé chưa bị hủy."
                      : "Đang xử lý hoàn tiền"}
                </span>
              ) : (
                <button className="btn-action" disabled={!canCancel || busy} onClick={cancel}>
                  {canCancel ? "Hủy vé và hoàn tiền" : "Đã quá hạn hủy vé"}
                </button>
              )}
            </div>
          )}
          {refundError && <p role="alert">{refundError}</p>}
          <div className="price-calc-row">
            <b>Tổng tiền</b>
            <span className="p-val final">{money(ticket.fare + ticket.fee)}</span>
          </div>
        </div>
      </div>
    </Modal>
  );
}
