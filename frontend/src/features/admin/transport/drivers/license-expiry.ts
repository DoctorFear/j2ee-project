import { vietnamLocalDateTime } from "@/lib/useClock";

const dayMs = 86_400_000;

export function licenseExpiryStatus(expiry: string | null, now: Date) {
  if (!expiry) return "unknown";
  const today = vietnamLocalDateTime(now).slice(0, 10);
  if (expiry < today) return "expired";
  const warningEnd = vietnamLocalDateTime(new Date(now.getTime() + 30 * dayMs)).slice(0, 10);
  return expiry <= warningEnd ? "soon" : "valid";
}
