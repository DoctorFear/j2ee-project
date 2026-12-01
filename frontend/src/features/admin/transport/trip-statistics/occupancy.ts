export function occupancyLevel(percent: number) {
  if (percent >= 80) return { label: "Cao", style: "bg-emerald-500/10 text-emerald-700 dark:text-emerald-300" };
  if (percent >= 50) return { label: "Trung bình", style: "bg-amber-500/10 text-amber-800 dark:text-amber-300" };
  return { label: "Thấp", style: "bg-muted text-muted-foreground" };
}
