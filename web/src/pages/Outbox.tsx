import { useMemo, useState } from "react";
import { ArrowRight, CornerDownRight } from "lucide-react";
import { api, type OutboxRow } from "../lib/api";
import { formatDateTime } from "../lib/format";
import { usePoll } from "../lib/usePoll";
import { isSimulated, outboxCapability, useIntegrations } from "../lib/integrations";
import { useReportStatus } from "../components/LiveStatus";
import { Badge, Card, EmptyLine, ErrorState, SimulatedBadge, Skeleton, Tabs, cn, type Tone } from "../components/ui";

type TabValue = "ALL" | "PENDING" | "SENDING" | "SENT" | "FAILED" | "CANCELLED";

const STATUS_LABEL: Record<string, string> = { PENDING: "Chờ gửi", SENDING: "Đang gửi", SENT: "Đã gửi", FAILED: "Lỗi", CANCELLED: "Đã huỷ" };
const STATUS_TONE: Record<string, Tone> = { PENDING: "neutral", SENDING: "primary", SENT: "success", FAILED: "error", CANCELLED: "neutral" };
const CHANNEL_LABEL: Record<string, string> = { ZNS: "Zalo ZNS", SMS: "SMS", ZALO_OA: "Zalo OA" };

const TEMPLATE_LABEL: Record<string, string> = {
  LEAD_THANKS: "Cảm ơn khách để lại thông tin",
  LEAD_ASSIGNED: "Báo lead mới cho tư vấn viên",
  LEAD_SLA_BREACH: "Cảnh báo lead quá 15 phút",
  APPOINTMENT_CONFIRMED: "Xác nhận lịch hẹn",
  APPOINTMENT_REMINDER: "Nhắc lịch hẹn",
  AFTERCARE: "Chăm sóc sau điều trị",
  SURVEY: "Khảo sát sau 7 ngày",
  REBOOK: "Mời đặt lại lịch",
  REACTIVATION: "Mời khách cũ quay lại",
};

interface Fallback {
  /** For a failed ZNS row: the SMS row that re-sent it. */
  smsFor: Map<number, OutboxRow>;
  /** For an SMS row: the ZNS row it stands in for. */
  znsFor: Map<number, OutboxRow>;
}

/** The worker re-enqueues a ZNS message that failed 3 times as SMS with the same recipient and template. */
export function linkFallbacks(rows: OutboxRow[]): Fallback {
  const smsFor = new Map<number, OutboxRow>();
  const znsFor = new Map<number, OutboxRow>();
  const sms = rows.filter((r) => r.channel === "SMS").sort((a, b) => a.id - b.id);
  const failedZns = rows.filter((r) => r.channel === "ZNS" && r.status === "FAILED").sort((a, b) => a.id - b.id);
  for (const zns of failedZns) {
    const match = sms.find((s) => s.id > zns.id && !znsFor.has(s.id) && s.recipient === zns.recipient && s.template === zns.template);
    if (match) {
      smsFor.set(zns.id, match);
      znsFor.set(match.id, zns);
    }
  }
  return { smsFor, znsFor };
}

export function Outbox() {
  const poll = usePoll(() => api.outbox(), 5000);
  useReportStatus(poll.updatedAt, poll.error);
  const { items } = useIntegrations();
  const [tab, setTab] = useState<TabValue>("ALL");
  const rows = poll.data ?? [];
  const links = useMemo(() => linkFallbacks(rows), [rows]);
  const counts = useMemo(() => {
    const c: Record<string, number> = { ALL: rows.length };
    rows.forEach((r) => (c[r.status] = (c[r.status] ?? 0) + 1));
    return c;
  }, [rows]);
  // Newest first, but a fallback SMS sits right under the ZNS message it replaced.
  const visible = useMemo(() => {
    const filtered = [...(tab === "ALL" ? rows : rows.filter((r) => r.status === tab))].sort((a, b) => b.id - a.id);
    const shown = new Set(filtered.map((r) => r.id));
    const ordered: OutboxRow[] = [];
    for (const row of filtered) {
      const parent = links.znsFor.get(row.id);
      if (parent && shown.has(parent.id)) continue;
      ordered.push(row);
      const child = links.smsFor.get(row.id);
      if (child && shown.has(child.id)) ordered.push(child);
    }
    return ordered;
  }, [rows, tab, links]);
  const fallbackCount = links.smsFor.size;

  const tabs = (["ALL", "PENDING", "SENDING", "SENT", "FAILED", "CANCELLED"] as const).map((value) => ({
    value,
    label: value === "ALL" ? "Tất cả" : STATUS_LABEL[value],
    count: counts[value] ?? 0,
  }));

  const simulatedChannels = (["ZNS", "SMS", "ZALO_OA"] as const).filter((ch) => isSimulated(items, outboxCapability(ch)) === true).map((ch) => CHANNEL_LABEL[ch]);

  return (
    <div className="flex flex-col gap-3">
      <Tabs items={tabs} value={tab} onChange={setTab} label="Lọc tin theo trạng thái" />

      <Card className="@container overflow-hidden">
        <div className="flex flex-wrap items-center gap-x-3 gap-y-2 border-b border-border px-4 py-3 text-sm sm:px-5">
          <p className="min-w-0 flex-1 text-muted text-pretty">
            ZNS lỗi 3 lần thì tự gửi lại bằng SMS.
            {fallbackCount > 0 && <span className="font-medium text-foreground"> {fallbackCount} tin đã chuyển sang SMS.</span>}
          </p>
          {simulatedChannels.length > 0 && (
            <span className="flex items-center gap-2 text-xs text-muted">
              <SimulatedBadge />
              {simulatedChannels.join(", ")}
            </span>
          )}
        </div>

        {poll.isLoading ? (
          <div className="flex flex-col gap-4 px-4 py-5 sm:px-5" aria-busy="true" aria-label="Đang tải tin nhắn">
            {[0, 1, 2, 3].map((i) => <Skeleton key={i} className="h-5 w-full" />)}
          </div>
        ) : !poll.data ? (
          <ErrorState error={poll.error ?? new Error("Không rõ lỗi")} onRetry={poll.reload} />
        ) : visible.length === 0 ? (
          <EmptyLine>
            {rows.length === 0 ? (
              <>
                Chưa có tin nào. Tin cảm ơn khách, xác nhận và nhắc lịch hẹn sẽ hiện ở đây sau khi có lead hoặc lịch hẹn.{" "}
                <a href="#/leads" className="inline-flex items-center gap-1 font-medium text-foreground underline-offset-4 hover:underline">
                  Sang trang Lead <ArrowRight className="size-3.5" aria-hidden />
                </a>
              </>
            ) : (
              `Không có tin nào ở mục ${tabs.find((t) => t.value === tab)?.label.toLowerCase()}.`
            )}
          </EmptyLine>
        ) : (
          <>
            <div className="hidden overflow-x-auto lg:block">
              <table className="w-full text-sm">
                <thead>
                  <tr className="border-b border-border text-left">
                    {["Kênh", "Người nhận", "Mẫu tin", "Trạng thái", "Lần thử", "Gửi sau", "Lỗi gần nhất"].map((h, i) => (
                      <th key={h} className={cn("px-3 py-2.5 text-xs font-medium whitespace-nowrap text-muted", i === 0 && "pl-4 sm:pl-5", i === 4 && "text-right", i === 6 && "pr-4 sm:pr-5", i === 5 && "hidden @4xl:table-cell")}>{h}</th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {visible.map((row) => (
                    <OutboxTableRow key={row.id} row={row} links={links} />
                  ))}
                </tbody>
              </table>
            </div>
            <ul className="divide-y divide-border lg:hidden">
              {visible.map((row) => (
                <OutboxListRow key={row.id} row={row} links={links} />
              ))}
            </ul>
          </>
        )}
      </Card>
    </div>
  );
}

function FallbackNote({ row, links }: { row: OutboxRow; links: Fallback }) {
  const sms = links.smsFor.get(row.id);
  const zns = links.znsFor.get(row.id);
  if (sms) return <span className="mt-0.5 block text-xs text-foreground/80">Đã chuyển sang SMS #{sms.id}</span>;
  if (zns) return <span className="mt-0.5 block text-xs text-muted">Dự phòng cho ZNS #{zns.id}</span>;
  if (row.channel === "ZNS" && row.status === "FAILED") return <span className="mt-0.5 block text-xs text-muted">Chưa có SMS dự phòng</span>;
  return null;
}

function OutboxTableRow({ row, links }: { row: OutboxRow; links: Fallback }) {
  const isFallbackSms = links.znsFor.has(row.id);
  const td = "px-3 py-3 align-top";
  return (
    <tr className={cn("border-b border-border last:border-b-0 hover:bg-surface-hover", isFallbackSms && "bg-primary-light/60")}>
      <td className={cn(td, "pl-4 whitespace-nowrap sm:pl-5")}>
        <div className={cn("flex gap-1.5", isFallbackSms && "pl-1")}>
          {isFallbackSms && <CornerDownRight className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden />}
          <div>
            <span className="font-medium text-foreground">{CHANNEL_LABEL[row.channel] ?? row.channel}</span>
            <FallbackNote row={row} links={links} />
          </div>
        </div>
      </td>
      <td className={cn(td, "whitespace-nowrap tabular-nums")}>{row.recipient}</td>
      <td className={td}>
        <span className="block text-foreground">{TEMPLATE_LABEL[row.template] ?? row.template}</span>
        {TEMPLATE_LABEL[row.template] && <span className="block font-mono text-xs text-muted">{row.template}</span>}
      </td>
      <td className={td}><Badge tone={STATUS_TONE[row.status] ?? "neutral"}>{STATUS_LABEL[row.status] ?? row.status}</Badge></td>
      <td className={cn(td, "text-right tabular-nums", row.attempts >= 3 && row.status === "FAILED" && "text-red-700")}>{row.attempts}</td>
      <td className={cn(td, "hidden whitespace-nowrap tabular-nums @4xl:table-cell")}>{formatDateTime(row.sendAfter)}</td>
      <td className={cn(td, "pr-4 sm:pr-5")}>
        {row.lastError ? <span className="line-clamp-2 max-w-72 text-xs text-red-700 [overflow-wrap:anywhere]" title={row.lastError}>{row.lastError}</span> : <span className="text-muted">—</span>}
      </td>
    </tr>
  );
}

function OutboxListRow({ row, links }: { row: OutboxRow; links: Fallback }) {
  return (
    <li className={cn("px-4 py-3", links.znsFor.has(row.id) && "bg-primary-light/60 pl-8")}>
      <div className="flex items-center gap-2">
        <p className="min-w-0 flex-1 truncate text-sm font-medium text-foreground">{TEMPLATE_LABEL[row.template] ?? row.template}</p>
        <Badge tone={STATUS_TONE[row.status] ?? "neutral"}>{STATUS_LABEL[row.status] ?? row.status}</Badge>
      </div>
      <p className="mt-0.5 text-xs text-muted tabular-nums">
        {CHANNEL_LABEL[row.channel] ?? row.channel} · {row.recipient} · thử {row.attempts} lần · {formatDateTime(row.sendAfter)}
      </p>
      <FallbackNote row={row} links={links} />
      {row.lastError && <p className="mt-1 line-clamp-2 text-xs text-red-700 [overflow-wrap:anywhere]">{row.lastError}</p>}
    </li>
  );
}
