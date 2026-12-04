import { z } from "zod";
import { text, optionalText } from "../shared/validation/fields";
import { dateOnlyString } from "../shared/validation/date-time";

export const driverSchema = z.object({
  fullName: text.max(150, "Tối đa 150 ký tự"),
  phone: text.max(20, "Tối đa 20 ký tự"),
  licenseNumber: optionalText.unwrap().max(50, "Tối đa 50 ký tự").nullable(),
  licenseClass: optionalText.unwrap().max(20, "Tối đa 20 ký tự").nullable(),
  licenseExpiryOn: dateOnlyString.nullable(),
});

export const driverUpdateSchema = driverSchema.extend({
  status: z.enum(["ACTIVE", "INACTIVE"]),
});
