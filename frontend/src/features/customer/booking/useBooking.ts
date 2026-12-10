// Quản lý lựa chọn ghế và phiên thanh toán
import { useEffect, useRef, useState } from "react";
import { ApiError } from "@/api/error";
import { useToast } from "@/components/shared/toast/toast-context";
import { useUser } from "@/features/auth";
import { bookingApi } from "@/features/customer/api/bookingApi";
import { fare } from "@/features/customer/model/pricing";
import { atStop, segment } from "@/features/customer/model/trip";
import type { CustomerJourney } from "@/features/customer/types/journey";
import type { BookingOrder, PaymentSession } from "@/features/customer/types/order";
import { useClock } from "@/lib/useClock";

export default function useBooking(
  trip: CustomerJourney,
  initialOrigin: string,
  initialDestination: string,
  onSeatsChanged: () => void
) {
  const { user } = useUser();
  const legacyKey = `futa-booking:${trip.code}`;
  const key = `futa-booking:${user?.id}:${trip.code}`;
  const [restoring, setRestoring] = useState(() =>
    Boolean(sessionStorage.getItem(key) ?? sessionStorage.getItem(legacyKey))
  );
  const [restoreAttempt, setRestoreAttempt] = useState(0);
  const [restoreFailed, setRestoreFailed] = useState(false);
  const [origin, setOrigin] = useState(initialOrigin);
  const [destination, setDestination] = useState(initialDestination);
  const [selected, setSelected] = useState<string[]>([]);
  const [contact, setContact] = useState({
    name: user?.fullName || "",
    phone: user?.phoneNumber || "",
    email: user?.email || "",
  });
  const [error, setError] = useState("");
  const [transitSelected, setTransitSelected] = useState(false);
  const [order, setOrder] = useState<BookingOrder | null>(null);
  const [canSimulate, setCanSimulate] = useState(false);
  const [payment, setPayment] = useState<PaymentSession | null>(null);
  const [deadline, setDeadline] = useState<number | null>(null);
  const [paymentNow, setPaymentNow] = useState(Date.now);
  const [busy, setBusy] = useState(false);
  const action = useRef(0);
  const pending = useRef(false);
  const mounted = useRef(false);
  const toast = useToast();
  const now = useClock();

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  function applyOrder(current: BookingOrder) {
    const receivedAt = Date.now();
    setOrder(current);
    setPaymentNow(receivedAt);
    setDeadline(receivedAt + Date.parse(current.expiresAt) - Date.parse(current.serverTime));
  }

  useEffect(() => {
    const savedKey = sessionStorage.getItem(key) ? key : legacyKey;
    const id = sessionStorage.getItem(savedKey);
    if (!id) return;
    const controller = new AbortController();
    const { signal } = controller;

    async function restore(bookingId: string) {
      let found = false;
      try {
        const value = await bookingApi.order(bookingId, signal);
        if (signal.aborted) return;
        if (!["HELD", "PAID", "PAYMENT_REVIEW"].includes(value.status)) {
          sessionStorage.removeItem(savedKey);
          return;
        }
        found = true;
        if (savedKey === legacyKey) {
          sessionStorage.setItem(key, bookingId);
          sessionStorage.removeItem(legacyKey);
        }
        setRestoreFailed(false);
        applyOrder(value);
        setSelected(value.seatCodes);
        setOrigin(value.originId);
        setDestination(value.destinationId);
        setContact(value.contact);
        if (value.status === "HELD") {
          const session = await bookingApi.pay(value.id, signal);
          if (!signal.aborted) setPayment(session);
        }
      } catch (error) {
        if (signal.aborted) return;
        if (!found) {
          if (error instanceof ApiError && [403, 404].includes(error.status ?? 0)) {
            sessionStorage.removeItem(savedKey);
            setRestoreFailed(false);
          } else {
            setRestoreFailed(true);
          }
        }
        setCanSimulate(error instanceof ApiError && error.errorCode === "PAYMENT_NOT_CONFIGURED");
        setError(error instanceof Error ? error.message : "Không khôi phục được phiên giữ chỗ.");
      } finally {
        if (!signal.aborted) setRestoring(false);
      }
    }

    void restore(id);
    return () => controller.abort();
  }, [key, legacyKey, restoreAttempt]);

  const heldId = order?.status === "HELD" ? order.id : null;
  useEffect(() => {
    if (!heldId || restoring) return;
    const controller = new AbortController();
    const { signal } = controller;
    let timeout: number;
    const tick = window.setInterval(() => setPaymentNow(Date.now()), 1000);

    async function poll(id: string) {
      const startedAt = action.current;
      try {
        if (pending.current) return;
        const current = await bookingApi.order(id, signal);
        if (signal.aborted || action.current !== startedAt) return;
        if (["EXPIRED", "CANCELLED"].includes(current.status)) {
          setOrder(null);
          setDeadline(null);
          setPayment(null);
          setCanSimulate(false);
          setSelected([]);
          setError("");
          sessionStorage.removeItem(key);
          onSeatsChanged();
          toast.info("Phiên giữ chỗ đã kết thúc. Vui lòng chọn ghế lại.");
          return;
        }
        applyOrder(current);
        if (current.status !== "HELD") {
          if (current.status === "PAID") sessionStorage.removeItem(key);
          return;
        }
      } catch (error) {
        if (!signal.aborted && action.current === startedAt) {
          setError(error instanceof Error ? error.message : "Không kiểm tra được thanh toán.");
        }
      } finally {
        if (!signal.aborted) timeout = window.setTimeout(() => void poll(id), 3000);
      }
    }

    timeout = window.setTimeout(() => void poll(heldId), 3000);
    return () => {
      controller.abort();
      window.clearInterval(tick);
      window.clearTimeout(timeout);
    };
  }, [heldId, key, onSeatsChanged, restoring, toast]);

  const part = segment(trip, origin, destination, now.getTime());
  const pickupAt = part ? atStop(trip, part.origin) : null;
  const price = order?.fare ?? fare(trip, origin, destination);
  const valid =
    contact.name.trim().length >= 2 &&
    /^0\d{9}$/.test(contact.phone) &&
    /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(contact.email);
  const available = trip.bookable && pickupAt !== null && Date.parse(pickupAt) > now.getTime();
  const locked = restoring || busy || restoreFailed;

  function toggle(seat: string) {
    if (order || locked || trip.soldSeats.includes(seat) || trip.heldSeats.includes(seat)) return;
    if (selected.includes(seat)) setSelected(selected.filter((code) => code !== seat));
    else if (selected.length >= 5) toast.warning("Mỗi đơn chỉ được chọn tối đa 5 ghế.");
    else {
      setSelected([...selected, seat]);
      setError("");
    }
  }

  function changeOrigin(id: string) {
    if (order || locked) return;
    setOrigin(id);
    const current = segment(trip, id, destination);
    if (current && Date.parse(atStop(trip, current.origin)) > Date.now()) return;
    const next = trip.stops.find((stop) => {
      const nextPart = segment(trip, id, stop.stationId);
      return nextPart && Date.parse(atStop(trip, nextPart.origin)) > Date.now();
    });
    if (next) setDestination(next.stationId);
  }

  function beginAction() {
    if (restoring || restoreFailed || pending.current) return false;
    pending.current = true;
    action.current += 1;
    setBusy(true);
    setError("");
    return true;
  }

  function endAction() {
    pending.current = false;
    if (mounted.current) setBusy(false);
  }

  async function startPayment() {
    if (order && order.status !== "HELD") return;
    if (
      !order &&
      (!selected.length ||
        !valid ||
        !part ||
        !trip.bookable ||
        transitSelected ||
        !pickupAt ||
        Date.parse(pickupAt) <= Date.now())
    )
      return;
    if (!beginAction()) return;
    setCanSimulate(false);
    try {
      const current = order ?? (await bookingApi.hold(trip.code, origin, destination, selected, contact));
      // Giữ mã đơn để có thể khôi phục nếu người dùng rời trang khi đang giữ ghế.
      sessionStorage.setItem(key, current.id);
      if (!mounted.current) return;
      applyOrder(current);
      const session = await bookingApi.pay(current.id);
      if (!mounted.current) return;
      setPayment(session);
      toast.info("Ghế được giữ tối đa 10 phút. Quét mã VietQR để thanh toán.");
    } catch (error) {
      if (!mounted.current) return;
      setCanSimulate(error instanceof ApiError && error.errorCode === "PAYMENT_NOT_CONFIGURED");
      setError(error instanceof Error ? error.message : "Không tạo được phiên thanh toán.");
    } finally {
      endAction();
    }
  }

  const allowSimulate = canSimulate || import.meta.env.DEV;

  async function simulatePayment() {
    if (!order || order.status !== "HELD" || !allowSimulate || !beginAction()) return;
    try {
      const updated = await bookingApi.simulatePay(order.id);
      if (updated.status === "PAID") sessionStorage.removeItem(key);
      if (!mounted.current) return;
      applyOrder(updated);
      if (updated.status === "PAID") toast.success("Thanh toán thành công! Vé điện tử đã được phát hành.");
    } catch (error) {
      if (mounted.current) setError(error instanceof Error ? error.message : "Không thể giả lập thanh toán.");
    } finally {
      endAction();
    }
  }

  async function cancelPayment() {
    if (!order || !beginAction()) return;
    const release = order.status === "HELD";
    try {
      if (release) await bookingApi.release(order.id);
      sessionStorage.removeItem(key);
      if (!mounted.current) return;
      setOrder(null);
      setDeadline(null);
      setPayment(null);
      setCanSimulate(false);
      setSelected([]);
      onSeatsChanged();
      if (release) toast.success("Đã hủy phiên thanh toán và nhả ghế.");
    } catch (error) {
      if (mounted.current) setError(error instanceof Error ? error.message : "Không hủy được phiên thanh toán.");
    } finally {
      endAction();
    }
  }

  return {
    origin,
    destination,
    pickupAt,
    selected,
    contact,
    setContact,
    error,
    retryRestore:
      restoreFailed && !restoring
        ? () => {
            if (!sessionStorage.getItem(key) && !sessionStorage.getItem(legacyKey)) {
              setRestoreFailed(false);
              setError("");
              return;
            }
            setRestoring(true);
            setError("");
            setRestoreAttempt((value) => value + 1);
          }
        : undefined,
    remaining: deadline === null ? 600 : Math.max(0, Math.ceil((deadline - paymentNow) / 1000)),
    success: order?.status === "PAID",
    paymentCode: order?.id || "",
    price,
    payment,
    order,
    busy: locked,
    disabled: locked || !selected.length || !valid || !part || !available || transitSelected,
    setTransitSelected,
    toggle,
    changeOrigin,
    setDestination: (id: string) => {
      if (!order && !locked) setDestination(id);
    },
    startPayment,
    simulatePayment: allowSimulate ? simulatePayment : undefined,
    cancelPayment,
  };
}
