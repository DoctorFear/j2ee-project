// Thông tin trạm dừng trong lộ trình
export type RouteStop = {
  stationId: string;
  address?: string | null;
  order: number;
  distanceKm: number;
  offsetMinutes: number;
  active: boolean;
  allowPickup?: boolean;
  allowDropOff?: boolean;
};
