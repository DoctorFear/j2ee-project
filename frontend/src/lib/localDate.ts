// Tính ngày tra cứu chuyến xe

// Lấy ngày địa phương và cộng số ngày cần tra cứu
export function localDate(offset = 0) {
  return vietnamLocalDate(new Date(), offset);
}

export function vietnamLocalDate(value: Date, offset = 0) {
  const date = new Date(value);
  date.setUTCDate(date.getUTCDate() + offset);
  return new Intl.DateTimeFormat("sv-SE", {
    timeZone: "Asia/Ho_Chi_Minh",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(date);
}
