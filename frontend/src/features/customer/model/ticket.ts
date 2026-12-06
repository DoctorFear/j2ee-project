import type { CustomerTicket } from "@/features/customer/api/bookingApi";
import type { Ticket } from "@/features/customer/types/ticket";
import { dateTime } from "@/lib/format";

export function isUpcomingTicket(ticket: CustomerTicket, now: number) {
  return (
    ticket.status !== "CANCELLED" &&
    ticket.tripStatus !== "CANCELLED" &&
    ticket.tripStatus !== "COMPLETED" &&
    (ticket.tripStatusVerified || Date.parse(ticket.arrivalAt) > now)
  );
}

export function ticketJourneyLabel(ticket: Ticket) {
  if (ticket.status === "CANCELLED") return "Đã hủy vé";
  if (ticket.tripStatus === "COMPLETED") return "Đã hoàn thành";
  if (ticket.tripStatus === "CANCELLED") return "Chuyến đã hủy";
  if (!ticket.tripStatusVerified) return "Chưa xác minh hành trình";
  if (ticket.tripStatus === "RUNNING") return "Đang chạy";
  if (ticket.tripStatus === "SCHEDULED") return "Sắp khởi hành";
  return "Chờ khởi hành";
}

export function tripStatusNotice(ticket: Ticket) {
  if (ticket.tripStatusVerified) return null;
  return ticket.tripStatusObservedAt
    ? `Lần xác minh chuyến gần nhất lúc ${dateTime(ticket.tripStatusObservedAt)}.`
    : "Chưa có dữ liệu xác minh trạng thái chuyến.";
}
