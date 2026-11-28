// Thin client for the CareFlow REST API (everything lives under /api).
// Endpoints marked "optional" are still being added on the backend: they resolve to `null`
// on 404 / 405 / 501 so screens can fall back instead of showing an error.

export type LeadStatus = "NEW" | "CONTACTED" | "BOOKED" | "LOST";
export type Priority = "HOT" | "WARM" | "COLD";
export type TriageStatus = "PENDING" | "DONE" | "FAILED";

export interface Lead {
  id: number;
  fullName: string;
  phone: string;
  service: string | null;
  utmSource: string | null;
  utmCampaign: string | null;
  status: LeadStatus;
  consultant: string | null;
  createdAt: string;
  firstContactedAt: string | null;
  overdue: boolean;
  // Coming soon: may be missing entirely.
  message?: string | null;
  priority?: Priority | null;
  aiService?: string | null;
  aiSummary?: string | null;
  triageStatus?: TriageStatus | null;
}

export interface ChannelRow {
  channel: string | null;
  leads: number;
  contacted: number;
  avgFirstResponseMinutes: number | null;
  booked: number;
  arrived: number;
  revenue: number;
  bookingRate: number;
  showUpRate: number;
}

export interface Summary {
  leads: number;
  contacted: number;
  booked: number;
  arrived: number;
  revenue: number;
  avgFirstResponseMinutes: number | null;
  overdueNow: number;
}

export interface DailyRow {
  day: string;
  leads: number;
  booked: number;
  revenue: number;
}

export type OutboxChannel = "ZNS" | "SMS" | "ZALO_OA";
export type OutboxStatus = "PENDING" | "SENDING" | "SENT" | "FAILED" | "CANCELLED";

export interface OutboxRow {
  id: number;
  channel: OutboxChannel | string;
  recipient: string;
  template: string;
  status: OutboxStatus | string;
  attempts: number;
  sendAfter: string | null;
  lastError: string | null;
}

export type Platform = "FACEBOOK" | "INSTAGRAM" | "THREADS" | "TIKTOK" | "YOUTUBE_SHORTS" | "ZALO_OA";
export type PostStatus = "DRAFT" | "APPROVED" | "PUBLISHED" | "REJECTED";

export interface Post {
  id: number;
  brief: string;
  platform: Platform | string;
  caption: string;
  hashtags: string | null;
  generatedBy: string | null;
  status: PostStatus | string;
  scheduledAt: string | null;
  publishedAt: string | null;
  externalPostId: string | null;
}

export interface Integration {
  key: string;
  name: string;
  mode: "live" | "simulated" | string;
  detail: string | null;
}

export class ApiError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

const OPTIONAL_MISSING = new Set([404, 405, 501]);

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  let response: Response;
  try {
    response = await fetch(`/api${path}`, {
      method,
      headers: body === undefined ? { Accept: "application/json" } : { Accept: "application/json", "Content-Type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError(0, "Không kết nối được máy chủ");
  }
  const text = await response.text();
  let data: unknown = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = null;
    }
  }
  if (!response.ok) {
    const serverMessage = data && typeof data === "object" && "error" in data ? String((data as { error: unknown }).error) : "";
    // Spring's default 404 body also has `error: "Not Found"`; only trust messages from our own handlers (4xx with text).
    const message = serverMessage && serverMessage !== "Not Found" && serverMessage !== "Internal Server Error"
      ? serverMessage
      : response.status >= 500
        ? "Máy chủ đang lỗi, thử lại sau ít phút"
        : `Yêu cầu không thành công (mã ${response.status})`;
    throw new ApiError(response.status, message);
  }
  return data as T;
}

// Endpoints that answered 404 are not asked again for a minute, so 5-second polling does not
// fill the network log with 404s while the backend is being deployed.
const missingUntil = new Map<string, number>();
const RECHECK_MS = 60_000;

async function optional<T>(path: string): Promise<T | null> {
  const key = path.split("?")[0];
  if ((missingUntil.get(key) ?? 0) > Date.now()) return null;
  try {
    const result = await request<T>("GET", path);
    missingUntil.delete(key);
    return result;
  } catch (error) {
    if (error instanceof ApiError && OPTIONAL_MISSING.has(error.status)) {
      missingUntil.set(key, Date.now() + RECHECK_MS);
      return null;
    }
    throw error;
  }
}

const q = (params: Record<string, string | number>) => new URLSearchParams(Object.entries(params).map(([k, v]) => [k, String(v)])).toString();

export const api = {
  channels: (from: string, to: string) => request<ChannelRow[]>("GET", `/dashboard/channels?${q({ from, to })}`),
  summary: (from: string, to: string) => optional<Summary>(`/dashboard/summary?${q({ from, to })}`),
  daily: (days: number) => optional<DailyRow[]>(`/dashboard/daily?${q({ days })}`),
  integrations: () => optional<Integration[]>("/integrations"),

  leads: () => request<Lead[]>("GET", "/leads"),
  markContacted: (id: number) => request<unknown>("POST", `/leads/${id}/contacted`),
  book: (id: number, scheduledAt: string) => request<{ appointmentId: number }>("POST", `/leads/${id}/appointments`, { scheduledAt }),

  outbox: () => request<OutboxRow[]>("GET", "/outbox"),

  posts: () => request<Post[]>("GET", "/content"),
  createDrafts: (brief: string, platforms: Platform[]) => request<{ postIds: number[] }>("POST", "/content/drafts", { brief, platforms }),
  updatePost: (id: number, caption: string, hashtags: string) => request<unknown>("PUT", `/content/${id}`, { caption, hashtags }),
  approvePost: (id: number, publishAt?: string) => request<unknown>("POST", `/content/${id}/approve`, publishAt ? { publishAt } : {}),
  rejectPost: (id: number) => request<unknown>("POST", `/content/${id}/reject`),

  seed: () => request<{ leads: number }>("POST", "/demo/seed"),
  testLead: (body: { fullName: string; phone: string; service: string; landingUrl: string; message?: string }) =>
    request<{ leadId: number; duplicate: boolean }>("POST", "/demo/leads", body),
  facebookLead: (body: { fullName: string; phone: string; service: string; message?: string }) =>
    request<{ leadId: number; duplicate?: boolean }>("POST", "/demo/facebook-lead", body),
};
