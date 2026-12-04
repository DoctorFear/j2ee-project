import { z } from "zod";
import { text, id, money } from "../shared/validation/fields";
import { dateTime, comparableDateTime } from "../shared/validation/date-time";

export const tripSchema = z
  .object({
    code: text.max(60, "Tối đa 60 ký tự"),
    routeId: id,
    vehicleId: id.nullable(),
    departureAt: dateTime,
    arrivalAt: dateTime,
    ticketPrice: money,
  })
  .refine((v) => comparableDateTime(v.arrivalAt) > comparableDateTime(v.departureAt), {
    message: "Giờ đến phải sau giờ khởi hành",
    path: ["arrivalAt"],
  });
