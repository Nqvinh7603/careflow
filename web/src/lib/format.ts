// Vietnamese formatting helpers. Money is formatted as a plain number + "đ" (not the ₫ glyph).
const TZ = "Asia/Ho_Chi_Minh";

const intFmt = new Intl.NumberFormat("vi-VN");
const oneDecimal = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 1, minimumFractionDigits: 1 });
const upToOneDecimal = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 1 });

export const formatInt = (value: number) => intFmt.format(value);
export const formatMoney = (value: number) => `${intFmt.format(value)} đ`;
export const formatPercent = (value: number) => `${oneDecimal.format(value)}%`;
export const formatMinutes = (value: number) => upToOneDecimal.format(value);

/** Short money for stat tiles: 31,5 tr / 1,28 tỷ. Returns [number, unit]. */
export function shortMoney(value: number): [string, string] {
  const abs = Math.abs(value);
  if (abs >= 1_000_000_000) return [new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 2 }).format(value / 1_000_000_000), "tỷ đ"];
  if (abs >= 1_000_000) return [upToOneDecimal.format(value / 1_000_000), "tr đ"];
  return [intFmt.format(value), "đ"];
}

const dateTime = new Intl.DateTimeFormat("vi-VN", { timeZone: TZ, day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit", hour12: false });
const dateTimeYear = new Intl.DateTimeFormat("vi-VN", { timeZone: TZ, day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit", hour12: false });
const dayMonth = new Intl.DateTimeFormat("vi-VN", { timeZone: TZ, day: "2-digit", month: "2-digit" });

/** "14:05 28/11" style, year only when it is not the current year (T16b). */
export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return "—";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "—";
  const sameYear = date.getFullYear() === new Date().getFullYear();
  const parts = (sameYear ? dateTime : dateTimeYear).formatToParts(date);
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? "";
  return `${get("hour")}:${get("minute")} ${get("day")}/${get("month")}${sameYear ? "" : `/${get("year")}`}`;
}

export function formatDayLabel(isoDay: string): string {
  // isoDay is YYYY-MM-DD, interpret as a calendar day (no TZ shift).
  const [, m, d] = isoDay.split("-");
  return `${d}/${m}`;
}

export const formatDayMonth = (date: Date) => dayMonth.format(date);

/** "vừa xong", "12 phút trước", "3 giờ trước", "2 ngày trước". */
export function timeAgo(iso: string, now = Date.now()): string {
  const diff = Math.max(0, now - new Date(iso).getTime());
  const minutes = Math.floor(diff / 60000);
  if (minutes < 1) return "vừa xong";
  if (minutes < 60) return `${minutes} phút trước`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours} giờ trước`;
  const days = Math.floor(hours / 24);
  return `${days} ngày trước`;
}

/** Duration in minutes → "25 phút", "3 giờ 10 phút", "2 ngày". */
export function formatDuration(minutes: number): string {
  if (minutes < 60) return `${Math.max(0, Math.floor(minutes))} phút`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) {
    const rest = Math.floor(minutes % 60);
    return rest ? `${hours} giờ ${rest} phút` : `${hours} giờ`;
  }
  return `${Math.floor(hours / 24)} ngày`;
}

export function minutesSince(iso: string, now = Date.now()) {
  return (now - new Date(iso).getTime()) / 60000;
}

/** Value for <input type="datetime-local"> from a Date, in local time. */
export function toLocalInput(date: Date): string {
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/** <input type="datetime-local"> value → ISO string with timezone. */
export function localInputToIso(value: string): string {
  return new Date(value).toISOString();
}

const CHANNEL_NAMES: Record<string, string> = {
  facebook: "Facebook",
  fb: "Facebook",
  instagram: "Instagram",
  tiktok: "TikTok",
  google: "Google",
  zalo: "Zalo",
  youtube: "YouTube",
  threads: "Threads",
  direct: "Trực tiếp",
  referral: "Giới thiệu",
};

export function channelName(source: string | null | undefined): string {
  if (!source || source === "(none)" || source === "unknown") return "Không rõ nguồn";
  return CHANNEL_NAMES[source.toLowerCase()] ?? source;
}

export const PLATFORM_NAMES: Record<string, string> = {
  FACEBOOK: "Facebook",
  INSTAGRAM: "Instagram",
  THREADS: "Threads",
  TIKTOK: "TikTok",
  YOUTUBE_SHORTS: "YouTube Shorts",
  ZALO_OA: "Zalo OA",
};

export const platformName = (platform: string) => PLATFORM_NAMES[platform] ?? platform;
