import { enumLabels } from "../constants/enum-labels";
import { formatMoney } from "./format-money";

const quantityUnits: Record<string, string> = {
  capacity: "chỗ",
  distanceKm: "km",
  durationMinutes: "phút",
  offsetMinutes: "phút",
};
const moneyFields = new Set(["basePrice", "ticketPrice", "collectedAmount", "refundedAmount", "netAmount"]);

export function formatLocalDate(value: string): string {
  const parts = /^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}:\d{2}(?::\d{2})?))?/.exec(value);
  if (!parts) return value;
  const [, year, month, day, time] = parts;
  return `${day}/${month}/${year}${time ? ` ${time}` : ""}`;
}

export function formatValue(field: string, value: unknown): string {
  if (value === null || value === undefined || value === "") return "—";
  if (typeof value === "boolean") return value ? "Có" : "Không";
  if (moneyFields.has(field) && typeof value === "number") return formatMoney(value);
  if (field === "occupancyPercent" && typeof value === "number")
    return value.toLocaleString("vi-VN", { maximumFractionDigits: 2 }) + "%";
  if (typeof value === "number" && field in quantityUnits)
    return `${value.toLocaleString("vi-VN")} ${quantityUnits[field]}`;
  if ((field.endsWith("At") || field === "licenseExpiryOn") && typeof value === "string") return formatLocalDate(value);
  if (field === "source") return value === "BOOKING" ? "Booking" : "Nhập tay";
  return enumLabels[String(value)] ?? String(value);
}
