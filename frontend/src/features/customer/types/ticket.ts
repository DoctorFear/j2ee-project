// Thông tin vé điện tử dùng chung các phân hệ
import type { Contact } from "@/features/customer/types/contact";
export type Ticket = {
  code: string;
  bookingId: string;
  tripCode: string;
  seatCode: string;
  originId: string;
  destinationId: string;
  passenger: Contact;
  fare: number;
  fee: number;
  paymentMethod: "PAYOS" | "MOMO" | "SIMULATED" | "SEED" | "UNKNOWN";
  status: "PAID" | "COMPLETED" | "CANCELLED";
  paymentStatus: string;
  tripStatus: string;
  tripStatusObservedAt: string | null;
  tripStatusVerified: boolean;
  qrToken: string;
};
