import { z } from "zod";
import { text, int, money } from "../shared/validation/fields";
import { dateTime, comparableDateTime } from "../shared/validation/date-time";

export const routeSchema = z
  .object({
    code: text.max(30, "Tối đa 30 ký tự"),
    versionNo: int.min(1, "Phiên bản phải lớn hơn 0"),
    name: text.max(200, "Tối đa 200 ký tự"),
    basePrice: money,
    effectiveFromAt: dateTime,
    effectiveToAt: dateTime.nullable(),
  })
  .refine((v) => !v.effectiveToAt || comparableDateTime(v.effectiveToAt) > comparableDateTime(v.effectiveFromAt), {
    message: "Ngày kết thúc phải sau ngày bắt đầu",
    path: ["effectiveToAt"],
  });

export const routeUpdateSchema = z
  .object({
    code: text.max(30, "Tối đa 30 ký tự"),
    versionNo: int.min(1, "Phiên bản phải lớn hơn 0"),
    name: text.max(200, "Tối đa 200 ký tự"),
    basePrice: money,
    effectiveFromAt: dateTime,
    effectiveToAt: dateTime.nullable(),
    status: z.enum(["ACTIVE", "INACTIVE"]),
  })
  .refine((v) => !v.effectiveToAt || comparableDateTime(v.effectiveToAt) > comparableDateTime(v.effectiveFromAt), {
    message: "Ngày kết thúc phải sau ngày bắt đầu",
    path: ["effectiveToAt"],
  });
