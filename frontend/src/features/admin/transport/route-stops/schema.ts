import { z } from "zod";
import { id, int } from "../shared/validation/fields";

export const routeStopSchema = z
  .object({
    routeId: id,
    stationId: id,
    stopOrder: int.min(1, "Thứ tự dừng phải lớn hơn 0"),
    distanceKm: z
      .number({ error: "Vui lòng nhập khoảng cách" })
      .min(0, "Không được âm")
      .max(99999999.99, "Tối đa 8 chữ số nguyên")
      .refine((v) => Math.abs(v * 100 - Math.round(v * 100)) < 0.00001, "Tối đa 2 chữ số thập phân"),
    offsetMinutes: int,
    allowPickup: z.boolean(),
    allowDropOff: z.boolean(),
  })
  .refine((v) => v.stopOrder !== 1 || (v.distanceKm === 0 && v.offsetMinutes === 0), {
    message: "Điểm dừng đầu tiên (thứ tự 1) phải có khoảng cách và thời gian xuất phát bằng 0",
    path: ["distanceKm"],
  });
