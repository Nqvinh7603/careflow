import { Bot, Megaphone, MessageCircle, MessageSquare, Send, Share2, Webhook } from "lucide-react";
import type { ComponentType } from "react";
import { api } from "../lib/api";
import { FALLBACK_INTEGRATIONS } from "../lib/integrations";
import { usePoll } from "../lib/usePoll";
import { useReportStatus } from "../components/LiveStatus";
import { Badge, Banner, Card, CardHeader, ErrorState, SimulatedBadge, Skeleton } from "../components/ui";

const ICONS: Record<string, ComponentType<{ className?: string }>> = {
  claude: Bot,
  "facebook-lead-ads": Megaphone,
  "facebook-page": Share2,
  "zalo-oa-form": Webhook,
  zns: MessageCircle,
  sms: MessageSquare,
  "social-other": Send,
};

export function Integrations() {
  const poll = usePoll(() => api.integrations(), 5000);
  useReportStatus(poll.updatedAt, poll.error);

  if (poll.isLoading) {
    return (
      <Card className="max-w-3xl">
        <div className="flex flex-col gap-5 p-5">{[0, 1, 2, 3].map((i) => <Skeleton key={i} className="h-10 w-full" />)}</div>
      </Card>
    );
  }
  if (poll.data === undefined) {
    return <Card className="max-w-3xl"><ErrorState error={poll.error ?? new Error("Không rõ lỗi")} onRetry={poll.reload} /></Card>;
  }

  const isFallback = poll.data === null;
  const items = poll.data ?? FALLBACK_INTEGRATIONS;
  const live = items.filter((i) => i.mode === "live").length;
  const simulated = items.filter((i) => i.mode === "simulated").length;

  return (
    <div className="flex max-w-3xl flex-col gap-3">
      {isFallback && (
        <Banner tone="info">
          Máy chủ này chưa trả danh sách tích hợp (<span className="font-mono text-xs">GET /api/integrations</span>). Bên dưới là cấu hình mặc định ghi trong README, chưa phải trạng thái thật.
        </Banner>
      )}
      <Card>
        <CardHeader
          title="Kết nối của CareFlow"
          description={`${live} đang chạy thật, ${simulated} mô phỏng. Bản mô phỏng ghi log thay vì gọi nhà cung cấp, đổi sang thật chỉ cần cấu hình khoá.`}
        />
        <ul className="mt-4 divide-y divide-border border-t border-border">
          {items.map((item) => {
            const Icon = ICONS[item.key] ?? Webhook;
            return (
              <li key={item.key} className="flex items-start gap-3 px-4 py-4 sm:px-5">
                <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-background text-foreground/70">
                  <Icon className="size-5" />
                </span>
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
                    <p className="text-sm font-medium text-foreground">{item.name}</p>
                    {item.mode === "live" ? (
                      <Badge tone="success" dot>Đang chạy thật</Badge>
                    ) : item.mode === "simulated" ? (
                      <SimulatedBadge />
                    ) : (
                      <Badge tone="neutral">Chưa rõ</Badge>
                    )}
                  </div>
                  {item.detail && <p className="mt-0.5 text-sm text-muted text-pretty">{item.detail}</p>}
                </div>
              </li>
            );
          })}
        </ul>
      </Card>
    </div>
  );
}
