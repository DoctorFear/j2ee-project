// Trang danh sách vé của khách hàng
import { useEffect, useState } from "react";
import { Ticket as TicketIcon } from "lucide-react";
import type { ReactNode } from "react";
import { Link } from "react-router-dom";
import { ErrorState, LoadingState } from "@/components/shared/AsyncState";
import PageHero from "@/features/customer/components/PageHero";
import TicketCard from "./components/TicketCard";
import TicketTabs from "./components/TicketTabs";
import TicketDetailModal from "./components/TicketDetailModal";
import TicketQrModal from "./components/TicketQrModal";
import { bookingApi, type CustomerTicket } from "@/features/customer/api/bookingApi";
import type { Ticket } from "@/features/customer/types/ticket";
import { isUpcomingTicket } from "@/features/customer/model/ticket";
import "@/features/customer/tickets/tickets.css";

// Ghép danh sách vé và các hộp thoại chi tiết, QR
export default function MyTicketsPage({ header }: { header: ReactNode }) {
  const [tickets, setTickets] = useState<CustomerTicket[]>([]);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);
  const [now, setNow] = useState(Date.now);
  const [revision, setRevision] = useState(0);
  const refresh = () => setRevision((value) => value + 1);
  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    let timeout: number;
    async function load() {
      try {
        const values = await bookingApi.tickets(signal);
        if (signal.aborted) return;
        setTickets(values);
        setError("");
      } catch (error) {
        if (!signal.aborted) setError(error instanceof Error ? error.message : "Không tải được danh sách vé.");
      } finally {
        if (!signal.aborted) {
          setLoading(false);
          setNow(Date.now());
          timeout = window.setTimeout(() => void load(), 15000);
        }
      }
    }
    void load();
    return () => {
      controller.abort();
      window.clearTimeout(timeout);
    };
  }, [revision]);
  const [tab, setTab] = useState<"PAID" | "COMPLETED">("PAID");
  const [modal, setModal] = useState<{ ticket: Ticket; qr: boolean } | null>(null);
  const currentTicket = tickets.find((ticket) => ticket.code === modal?.ticket.code);
  const upcomingTickets: CustomerTicket[] = [];
  const historyTickets: CustomerTicket[] = [];
  for (const ticket of tickets) {
    (isUpcomingTicket(ticket, now) ? upcomingTickets : historyTickets).push(ticket);
  }
  const visibleTickets = tab === "PAID" ? upcomingTickets : historyTickets;
  const bookingGroups = Array.from(
    visibleTickets
      .reduce((groups, ticket) => {
        const key = ticket.bookingId || ticket.code;
        groups.set(key, [...(groups.get(key) ?? []), ticket]);
        return groups;
      }, new Map<string, CustomerTicket[]>())
      .entries()
  );
  return (
    <div className="tickets-page">
      {header}
      <PageHero
        icon={<TicketIcon size={26} />}
        title="Danh sách vé của tôi"
        subtitle="Xem, quản lý và hiển thị mã QR lên xe cho các chuyến đã đặt."
      >
        <span className="hero-chip">{upcomingTickets.length} vé sắp đi</span>
      </PageHero>
      <div className="ticket-history-wrapper">
        <TicketTabs tab={tab} onChange={setTab} upcoming={upcomingTickets.length} history={historyTickets.length} />
        {loading && <LoadingState message="Đang tải vé…" />}
        {error && <ErrorState error={error} retry={refresh} />}
        {!loading && !error && bookingGroups.length === 0 && (
          <div className="ticket-empty">
            <TicketIcon size={42} />
            <strong>{tab === "PAID" ? "Bạn chưa có vé sắp đi" : "Chưa có vé trong lịch sử"}</strong>
            <p>Tìm chuyến xe phù hợp và đặt vé chỉ trong vài bước.</p>
            <Link to="/" className="ticket-empty-btn">
              Tìm chuyến xe
            </Link>
          </div>
        )}
        <div className="ticket-list">
          {bookingGroups.map(([bookingId, bookingTickets]) => (
            <TicketCard
              key={bookingId}
              bookingId={bookingId}
              tickets={bookingTickets}
              upcoming={tab === "PAID"}
              onDetail={(ticket) => setModal({ ticket, qr: false })}
              onQr={(ticket) => setModal({ ticket, qr: true })}
            />
          ))}
        </div>
      </div>
      {modal &&
        currentTicket &&
        (modal.qr && isUpcomingTicket(currentTicket, now) ? (
          <TicketQrModal
            ticket={currentTicket}
            onClose={() => {
              setModal(null);
              refresh();
            }}
          />
        ) : (
          <TicketDetailModal
            key={currentTicket.code}
            ticket={currentTicket}
            trip={currentTicket.trip}
            now={now}
            onClose={() => {
              setModal(null);
              refresh();
            }}
          />
        ))}
    </div>
  );
}
