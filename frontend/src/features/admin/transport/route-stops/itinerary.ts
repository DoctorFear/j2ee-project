import type { RouteStop } from "./types";
import type { Station } from "../stations/types";
export function itineraryIssues(stops: RouteStop[], stations: Station[]) {
  const issues: string[] = [];
  if (stops.length < 2) issues.push("Lộ trình cần ít nhất hai điểm.");
  stops.forEach((s, i) => {
    const previous = stops[i - 1],
      station = stations.find((v) => v.id === s.stationId),
      label = "Điểm " + s.stopOrder + " (" + (station?.name ?? s.stationId) + "): ";
    if (s.stopOrder !== i + 1) issues.push(label + "thứ tự cần là " + (i + 1) + ".");
    if (i === 0 && (!s.allowPickup || s.allowDropOff || s.distanceKm !== 0 || s.offsetMinutes !== 0))
      issues.push(label + "điểm đầu chỉ đón khách, km và phút bằng 0.");
    if (i === stops.length - 1 && (s.allowPickup || !s.allowDropOff)) issues.push(label + "điểm cuối chỉ trả khách.");
    if (previous && (s.distanceKm <= previous.distanceKm || s.offsetMinutes <= previous.offsetMinutes))
      issues.push(label + "km và phút phải tăng so với điểm trước.");
    if (station?.status === "INACTIVE" && (s.allowPickup || s.allowDropOff))
      issues.push(label + "trạm ngừng hoạt động nhưng còn đón/trả.");
  });
  return issues;
}
