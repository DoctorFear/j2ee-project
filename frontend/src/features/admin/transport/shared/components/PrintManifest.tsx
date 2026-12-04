import { Button } from "@/components/ui/button";
import type { TripPassenger } from "../../trips/types";
export function PrintManifest({ code, passengers }: { code: string; passengers: TripPassenger[] }) {
  function print() {
    const w = window.open("", "_blank", "popup,width=850,height=700");
    if (!w) return;
    w.opener = null;
    const doc = w.document;
    doc.title = "Danh sách hành khách · " + code;
    const title = doc.createElement("h1");
    title.textContent = doc.title;
    doc.body.append(title);
    const table = doc.createElement("table");
    const headings = ["Ghế", "Họ tên liên hệ", "Điện thoại", "Mã vé", "Lên xe"];
    const row = table.createTHead().insertRow();
    for (const label of headings) {
      const th = doc.createElement("th");
      th.textContent = label;
      row.append(th);
    }
    const body = table.createTBody();
    for (const p of passengers) {
      const r = body.insertRow();
      for (const value of [
        p.seatCode,
        p.customerName,
        p.customerPhone,
        p.ticketCode,
        p.boarded ? "Đã lên" : "Chưa lên",
      ])
        r.insertCell().textContent = value;
    }
    const style = doc.createElement("style");
    style.textContent =
      "body{font:14px sans-serif}table{width:100%;border-collapse:collapse}th,td{border:1px solid #888;padding:8px;text-align:left}tr{break-inside:avoid}";
    doc.head.append(style);
    doc.body.append(table);
    w.focus();
    w.print();
  }
  return (
    <Button variant="outline" disabled={!passengers.length} onClick={print}>
      In danh sách hành khách
    </Button>
  );
}
