import { createContext, useContext, type ReactNode } from "react";
import { api, type Integration } from "./api";
import { usePoll } from "./usePoll";

export interface IntegrationsState {
  items: Integration[];
  /** true when the server does not expose /api/integrations yet and we show the documented defaults. */
  isFallback: boolean;
  isLoading: boolean;
  error: Error | null;
  reload: () => Promise<void>;
}

// Same keys as GET /api/integrations, with the defaults the README documents. Used only until the
// endpoint is deployed; the UI says so next to the list.
export const FALLBACK_INTEGRATIONS: Integration[] = [
  { key: "claude", name: "Claude API", mode: "simulated", detail: "Chưa xác nhận có API key: phân loại lead bằng luật từ khoá, caption bằng mẫu" },
  { key: "facebook-lead-ads", name: "Facebook Lead Ads", mode: "simulated", detail: "Webhook thật, dữ liệu lead giả lập" },
  { key: "facebook-page", name: "Đăng bài Facebook Page", mode: "simulated", detail: "Giả lập, trả về id bài viết" },
  { key: "zns", name: "Zalo ZNS", mode: "simulated", detail: "Giả lập; SĐT đuôi 9 sẽ lỗi để thấy chuyển SMS" },
  { key: "sms", name: "SMS", mode: "simulated", detail: "Giả lập" },
  { key: "social-other", name: "Instagram, Threads, TikTok, YouTube Shorts", mode: "simulated", detail: "Giả lập" },
];

const Context = createContext<IntegrationsState>({ items: FALLBACK_INTEGRATIONS, isFallback: true, isLoading: false, error: null, reload: async () => {} });

export function IntegrationsProvider({ children, intervalMs = 60000 }: { children: ReactNode; intervalMs?: number }) {
  const poll = usePoll(() => api.integrations(), intervalMs);
  const value: IntegrationsState = {
    items: poll.data ?? FALLBACK_INTEGRATIONS,
    isFallback: !poll.data,
    isLoading: poll.isLoading,
    error: poll.error,
    reload: poll.reload,
  };
  return <Context.Provider value={value}>{children}</Context.Provider>;
}

export const useIntegrations = () => useContext(Context);

const KEYS = {
  ai: ["claude", "ai"],
  facebook_leads: ["facebook-lead-ads"],
  facebook_page: ["facebook-page"],
  social_other: ["social-other"],
  zns: ["zns"],
  sms: ["sms"],
  zalo_oa: ["zalo-oa", "zalo_oa"],
} as const;

export type Capability = keyof typeof KEYS;

/** Is a capability simulated on this server? null when the server does not list it. */
export function isSimulated(items: Integration[], capability: Capability): boolean | null {
  const keys: readonly string[] = KEYS[capability];
  const found = items.find((item) => keys.includes(item.key));
  if (!found) return null;
  if (found.mode === "simulated") return true;
  if (found.mode === "live") return false;
  return null;
}

export const outboxCapability = (channel: string): Capability => (channel === "SMS" ? "sms" : channel === "ZALO_OA" ? "zalo_oa" : "zns");
export const publisherCapability = (platform: string): Capability => (platform === "FACEBOOK" ? "facebook_page" : "social_other");
