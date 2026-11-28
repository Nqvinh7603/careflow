import { useMemo, useState, type ReactNode } from "react";
import { ArrowRight, Database } from "lucide-react";
import { CartesianGrid, Line, LineChart, ReferenceDot, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { api, type ChannelRow, type DailyRow, type Lead, type Summary } from "../lib/api";
import { channelName, formatDayLabel, formatDuration, formatInt, formatMinutes, formatMoney, formatPercent, minutesSince, shortMoney } from "../lib/format";
import { useNow, usePoll } from "../lib/usePoll";
import { useReportStatus } from "../components/LiveStatus";
import { Button, Card, CardHeader, ErrorState, Skeleton, cn, useToast } from "../components/ui";

const DAYS = 30;
const SLA_MINUTES = 15;

interface OverviewData {
  channels: ChannelRow[];
  summary: Summary;
  summaryIsComputed: boolean;
  daily: DailyRow[] | null;
  leads: Lead[];
}

function rangeIso() {
  const to = new Date();
  const from = new Date(to);
  from.setDate(from.getDate() - DAYS);
  from.setHours(0, 0, 0, 0);
  return { from: from.toISOString(), to: to.toISOString() };
}

function computeSummary(channels: ChannelRow[], leads: Lead[]): Summary {
  const sum = (key: "leads" | "contacted" | "booked" | "arrived" | "revenue") => channels.reduce((total, row) => total + (row[key] ?? 0), 0);
  // Weighted by contacted leads: a channel with 2 calls should not count as much as one with 20.
  const weighted = channels.filter((row) => row.avgFirstResponseMinutes !== null && row.contacted > 0);
  const weight = weighted.reduce((total, row) => total + row.contacted, 0);
  const avg = weight > 0 ? weighted.reduce((total, row) => total + (row.avgFirstResponseMinutes ?? 0) * row.contacted, 0) / weight : null;
  return {
    leads: sum("leads"),
    contacted: sum("contacted"),
    booked: sum("booked"),
    arrived: sum("arrived"),
    revenue: sum("revenue"),
    avgFirstResponseMinutes: avg,
    overdueNow: leads.filter((lead) => lead.overdue).length,
  };
}

async function loadOverview(): Promise<OverviewData> {
  const { from, to } = rangeIso();
  const [channels, summary, daily, leads] = await Promise.all([
    api.channels(from, to),
    api.summary(from, to).catch(() => null),
    api.daily(DAYS).catch(() => null),
    api.leads().catch(() => [] as Lead[]),
  ]);
  const computed = computeSummary(channels, leads);
  return {
    channels: [...channels].sort((a, b) => b.leads - a.leads),
    summary: summary ? { ...computed, ...summary, overdueNow: summary.overdueNow ?? computed.overdueNow } : computed,
    summaryIsComputed: !summary,
    daily: daily && daily.length > 0 ? daily : null,
    leads,
  };
}

const pct = (part: number, whole: number) => (whole > 0 ? (part / whole) * 100 : null);

export function Overview() {
  const poll = usePoll(loadOverview, 5000);
  useReportStatus(poll.updatedAt, poll.error);
  const toast = useToast();
  const [seeding, setSeeding] = useState(false);

  const seed = async () => {
    setSeeding(true);
    try {
      const result = await api.seed();
      toast({ tone: "success", title: `Đã tạo ${formatInt(result?.leads ?? 0)} lead mẫu` });
      await poll.reload();
    } catch (error) {
      toast({ tone: "error", title: "Không tạo được dữ liệu mẫu", description: (error as Error).message });
    } finally {
      setSeeding(false);
    }
  };

  if (poll.isLoading) return <OverviewSkeleton />;
  if (!poll.data) return <Card><ErrorState error={poll.error ?? new Error("Không rõ lỗi")} onRetry={poll.reload} /></Card>;

  const { summary, channels, daily, leads } = poll.data;
  const isEmpty = summary.leads === 0 && leads.length === 0;

  if (isEmpty) {
    return (
      <Card className="mx-auto max-w-xl">
        <div className="flex flex-col items-start gap-3 p-5 sm:p-6">
          <span className="grid size-10 place-items-center rounded-xl bg-primary-light text-primary">
            <Database className="size-5" aria-hidden />
          </span>
          <div>
            <h2 className="text-base font-semibold text-foreground">Chưa có lead nào trong 30 ngày qua</h2>
            <p className="mt-1 text-sm text-muted text-pretty">
              Tạo bộ dữ liệu mẫu để xem số theo kênh, tốc độ gọi lại và doanh thu. Hoặc gửi một lead thử ở trang Lead.
            </p>
          </div>
          <div className="mt-1 flex flex-wrap gap-2">
            <Button variant="primary" isLoading={seeding} onClick={seed}>Tạo dữ liệu mẫu</Button>
            <a href="#/leads" className="inline-flex min-h-10 items-center rounded-xl border border-border-strong bg-surface px-4 text-sm font-medium text-foreground hover:bg-button-hover">Gửi lead thử</a>
          </div>
        </div>
      </Card>
    );
  }

  return (
    <div className="flex flex-col gap-3">
      <p className="text-xs text-muted">
        30 ngày gần nhất, tính theo ngày lead vào{poll.data.summaryIsComputed ? " · cộng từ bảng kênh" : ""}
      </p>
      <KpiStrip summary={summary} />

      <div className="grid gap-3 lg:grid-cols-3">
        {daily ? (
          <DailyChart rows={daily} className="lg:col-span-2" />
        ) : (
          <ChannelTable rows={channels} className="lg:col-span-2" />
        )}
        <ResponseCard summary={summary} leads={leads} />
      </div>

      {daily && <ChannelTable rows={channels} />}
    </div>
  );
}

/* ---------- KPI strip ---------- */

function Kpi({ label, value, unit, sub, title }: { label: string; value: string; unit?: string; sub: ReactNode; title?: string }) {
  return (
    <div className="grid min-w-0 grid-rows-subgrid row-span-3 content-start bg-surface p-4 sm:p-5" title={title}>
      <p className="text-xs font-medium text-muted">{label}</p>
      <p className="mt-1 text-xl font-semibold tracking-tight tabular-nums text-foreground sm:text-2xl">
        {value}
        {unit && <span className="ml-1 font-semibold text-muted">{unit}</span>}
      </p>
      <p className="mt-1 truncate text-xs text-muted">{sub}</p>
    </div>
  );
}

function KpiStrip({ summary }: { summary: Summary }) {
  const contactedPct = pct(summary.contacted, summary.leads);
  const bookedPct = pct(summary.booked, summary.leads);
  const arrivedPct = pct(summary.arrived, summary.booked);
  const [money, moneyUnit] = shortMoney(summary.revenue);
  const perArrival = summary.arrived > 0 ? summary.revenue / summary.arrived : null;
  return (
    <div className="grid grid-cols-2 gap-px overflow-hidden rounded-2xl border border-border-strong bg-border-strong lg:grid-cols-4">
      <Kpi label="Lead" value={formatInt(summary.leads)} sub={<>Đã gọi {formatInt(summary.contacted)}{contactedPct !== null && <> · {formatPercent(contactedPct)}</>}</>} />
      <Kpi label="Đặt lịch" value={formatInt(summary.booked)} sub={bookedPct !== null ? <>Tỷ lệ đặt {formatPercent(bookedPct)}</> : "Chưa có lead"} />
      <Kpi label="Đến khám" value={formatInt(summary.arrived)} sub={arrivedPct !== null ? <>Tỷ lệ đến {formatPercent(arrivedPct)}</> : "Chưa có lịch hẹn"} />
      <Kpi
        label="Doanh thu"
        value={money}
        unit={moneyUnit}
        title={formatMoney(summary.revenue)}
        sub={perArrival !== null ? <>TB {formatMoney(Math.round(perArrival))} / khách</> : "Chưa có khách đến"}
      />
    </div>
  );
}

/* ---------- Response speed (SLA) ---------- */

function ResponseCard({ summary, leads }: { summary: Summary; leads: Lead[] }) {
  const now = useNow(30000);
  const overdue = leads
    .filter((lead) => lead.overdue && lead.status === "NEW")
    .sort((a, b) => new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime());
  const avg = summary.avgFirstResponseMinutes;
  const isSlow = avg !== null && avg > SLA_MINUTES;
  return (
    <Card className="flex flex-col">
      <CardHeader title="Tốc độ gọi lại" description={`Mục tiêu: gọi lead mới trong ${SLA_MINUTES} phút`} />
      <div className="grid grid-cols-2 gap-px border-y border-border bg-border mt-4">
        <div className="min-w-0 bg-surface px-4 py-3 sm:px-5">
          <p className="text-xs font-medium text-muted">Phản hồi đầu TB</p>
          <p className="mt-1 text-lg font-semibold tabular-nums text-foreground">
            {avg === null ? <span className="font-normal text-muted">—</span> : <>{formatMinutes(avg)}<span className="ml-1 text-muted">phút</span></>}
          </p>
          <p className={cn("mt-0.5 text-xs text-pretty", isSlow ? "text-amber-700" : "text-muted")}>
            {avg === null ? "Chưa có lead được gọi" : isSlow ? `Quá mục tiêu ${formatMinutes(avg - SLA_MINUTES)} phút` : "Trong mục tiêu"}
          </p>
        </div>
        <div className="min-w-0 bg-surface px-4 py-3 sm:px-5">
          <p className="text-xs font-medium text-muted">Đang quá {SLA_MINUTES} phút</p>
          <p className={cn("mt-1 text-lg font-semibold tabular-nums", summary.overdueNow > 0 ? "text-amber-700" : "text-foreground")}>{formatInt(summary.overdueNow)}</p>
          <p className="mt-0.5 text-xs text-muted">{summary.overdueNow > 0 ? "lead chưa ai gọi" : "Không lead nào chờ"}</p>
        </div>
      </div>
      {overdue.length > 0 ? (
        <ul className="flex flex-col gap-1 px-2 py-2">
          {overdue.slice(0, 5).map((lead) => (
            <li key={lead.id}>
              <a href={`#/leads?status=NEW`} className="flex items-center gap-3 rounded-xl px-2 py-2 outline-hidden hover:bg-item-hover sm:px-3">
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm font-medium text-foreground">{lead.fullName}</p>
                  <p className="truncate text-xs text-muted">
                    {lead.service ?? "Chưa rõ dịch vụ"} · {channelName(lead.utmSource)}
                  </p>
                </div>
                <span className="shrink-0 text-xs font-medium tabular-nums text-amber-700">chờ {formatDuration(minutesSince(lead.createdAt, now))}</span>
              </a>
            </li>
          ))}
        </ul>
      ) : (
        <p className="flex flex-1 items-center justify-center px-4 py-8 text-center text-sm text-muted">Không có lead nào đang chờ quá {SLA_MINUTES} phút</p>
      )}
      <div className="mt-auto border-t border-border px-4 py-2 sm:px-5">
        <a href="#/leads" className="inline-flex h-8 items-center gap-1.5 text-sm font-medium text-foreground outline-hidden hover:underline underline-offset-4">
          Mở hàng đợi lead
          <ArrowRight className="size-4" aria-hidden />
        </a>
      </div>
    </Card>
  );
}

/* ---------- Daily chart: 30 points, so a line (charts.md, "Cột hay đường") ---------- */

function DailyChart({ rows, className }: { rows: DailyRow[]; className?: string }) {
  const [active, setActive] = useState<number | null>(null);
  const data = useMemo(() => rows.map((row) => ({ ...row, label: formatDayLabel(row.day) })), [rows]);
  const index = active ?? data.length - 1;
  const point = data[index];
  const isLast = index === data.length - 1;
  const totals = data.reduce((acc, row) => ({ leads: acc.leads + row.leads, booked: acc.booked + row.booked }), { leads: 0, booked: 0 });
  const tickEvery = Math.max(1, Math.round(data.length / 6));

  return (
    <Card className={cn("flex flex-col", className)}>
      <CardHeader
        title="Lead và lịch hẹn mỗi ngày"
        description={`${formatInt(totals.leads)} lead, ${formatInt(totals.booked)} lịch hẹn trong ${data.length} ngày`}
        actions={
          <div className="flex items-center gap-4 text-xs text-muted">
            <span className="flex items-center gap-1.5"><span aria-hidden className="h-0.5 w-4 rounded-full bg-chart-fill" />Lead</span>
            <span className="flex items-center gap-1.5"><span aria-hidden className="h-0.5 w-4 rounded-full bg-chart-fill/45" />Đặt lịch</span>
          </div>
        }
      />
      <p className="mt-3 px-4 text-sm tabular-nums sm:px-5" aria-live="off">
        <span className="text-muted">{isLast ? "Hôm nay" : point.label} · </span>
        <span className="font-semibold text-foreground">{formatInt(point.leads)} lead</span>
        <span className="text-muted"> · </span>
        <span className="font-semibold text-foreground">{formatInt(point.booked)} đặt lịch</span>
      </p>
      <div
        className="mt-2 min-h-[15rem] flex-1 px-2 pb-3 sm:px-3"
        role="img"
        aria-label={`Lead và lịch hẹn ${data.length} ngày gần nhất: tổng ${totals.leads} lead, ${totals.booked} lịch hẹn`}
        onMouseLeave={() => setActive(null)}
      >
        <ResponsiveContainer width="100%" height="100%" minHeight={240}>
          <LineChart
            data={data}
            margin={{ top: 12, right: 12, bottom: 0, left: 0 }}
            onMouseMove={(state) => {
              const i = state?.activeTooltipIndex;
              if (i !== undefined && i !== null) setActive(Number(i));
            }}
          >
            <CartesianGrid vertical={false} stroke="var(--border-strong)" />
            <YAxis allowDecimals={false} axisLine={false} tickLine={false} tickCount={4} width={32} tick={{ fill: "var(--muted)", fontSize: 12 }} domain={[0, "auto"]} />
            <XAxis
              dataKey="label"
              tickLine={false}
              axisLine={{ stroke: "var(--border-strong)" }}
              interval={0}
              tick={(props: { x?: number | string; y?: number | string; payload?: { value?: unknown; index?: number } }) => {
                const i = props.payload?.index ?? 0;
                const x = Number(props.x ?? 0);
                const y = Number(props.y ?? 0);
                const last = data.length - 1;
                if (i !== last && (last - i) % tickEvery !== 0) return <g />;
                if (i !== last && last - i < tickEvery * 0.6) return <g />;
                const anchor = i === 0 ? "start" : i === last ? "end" : "middle";
                return (
                  <text x={x} y={y + 14} textAnchor={anchor} fill="var(--muted)" fontSize={12}>
                    {i === last ? "Hôm nay" : String(props.payload?.value ?? "")}
                  </text>
                );
              }}
            />
            <Tooltip content={() => null} cursor={{ stroke: "var(--border-strong)" }} />
            <Line type="monotone" dataKey="leads" stroke="var(--chart-fill)" strokeWidth={2} dot={false} activeDot={false} isAnimationActive={false} />
            <Line type="monotone" dataKey="booked" stroke="var(--chart-fill)" strokeOpacity={0.45} strokeWidth={2} dot={false} activeDot={false} isAnimationActive={false} />
            <ReferenceDot x={point.label} y={point.leads} r={4} fill="var(--chart-fill)" stroke="var(--surface)" strokeWidth={2} />
            <ReferenceDot x={point.label} y={point.booked} r={4} fill="color-mix(in srgb, var(--chart-fill) 45%, white)" stroke="var(--surface)" strokeWidth={2} />
          </LineChart>
        </ResponsiveContainer>
      </div>
    </Card>
  );
}

/* ---------- Channel table ---------- */

function RateCell({ value }: { value: number }) {
  return (
    <div className="flex items-center justify-end gap-2">
      <span className="hidden h-1.5 w-12 rounded-full bg-foreground/5 @4xl:block" aria-hidden>
        <span className="block h-1.5 rounded-full bg-primary" style={{ width: `${Math.min(100, Math.max(0, value))}%` }} />
      </span>
      <span className="w-12 text-right">{formatPercent(value)}</span>
    </div>
  );
}

function ChannelTable({ rows, className }: { rows: ChannelRow[]; className?: string }) {
  const total = rows.reduce(
    (acc, row) => ({ leads: acc.leads + row.leads, contacted: acc.contacted + row.contacted, booked: acc.booked + row.booked, arrived: acc.arrived + row.arrived, revenue: acc.revenue + row.revenue }),
    { leads: 0, contacted: 0, booked: 0, arrived: 0, revenue: 0 },
  );
  const th = "px-3 py-2.5 text-xs font-medium text-muted whitespace-nowrap";
  const td = "px-3 py-3 whitespace-nowrap tabular-nums";
  return (
    <Card className={cn("@container flex flex-col", className)}>
      <CardHeader title="Hiệu quả theo kênh" description="Gom theo utm_source của lead. Tỷ lệ đến = đến khám / đặt lịch" />
      {rows.length === 0 ? (
        <p className="px-4 py-10 text-center text-sm text-muted">Chưa có lead nào trong khoảng này</p>
      ) : (
        <>
          {/* sm and up: table */}
          <div className="mt-3 hidden overflow-x-auto sm:block">
            <table className="w-full text-sm">
              <thead>
                <tr className="border-b border-border text-right">
                  <th className={cn(th, "pl-4 text-left sm:pl-5")}>Kênh</th>
                  <th className={th}>Lead</th>
                  <th className={cn(th, "hidden @3xl:table-cell")}>Đã gọi</th>
                  <th className={th}>Phản hồi TB</th>
                  <th className={cn(th, "hidden @3xl:table-cell")}>Đặt lịch</th>
                  <th className={th}>Tỷ lệ đặt</th>
                  <th className={cn(th, "hidden @3xl:table-cell")}>Đến khám</th>
                  <th className={th}>Tỷ lệ đến</th>
                  <th className={cn(th, "pr-4 sm:pr-5")}>Doanh thu</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <tr key={row.channel ?? "none"} className="border-b border-border text-right last:border-b-0">
                    <td className={cn(td, "sticky left-0 bg-surface pl-4 text-left font-medium text-foreground sm:pl-5")}><span className="block max-w-40 truncate" title={channelName(row.channel)}>{channelName(row.channel)}</span></td>
                    <td className={td}>{formatInt(row.leads)}</td>
                    <td className={cn(td, "hidden @3xl:table-cell")}>{formatInt(row.contacted)}</td>
                    <td className={cn(td, row.avgFirstResponseMinutes !== null && row.avgFirstResponseMinutes > SLA_MINUTES && "text-amber-700")}>
                      {row.avgFirstResponseMinutes === null ? <span className="text-muted">—</span> : `${formatMinutes(row.avgFirstResponseMinutes)} phút`}
                    </td>
                    <td className={cn(td, "hidden @3xl:table-cell")}>{formatInt(row.booked)}</td>
                    <td className={td}><RateCell value={row.bookingRate} /></td>
                    <td className={cn(td, "hidden @3xl:table-cell")}>{formatInt(row.arrived)}</td>
                    <td className={td}>{row.booked > 0 ? <RateCell value={row.showUpRate} /> : <span className="text-muted">—</span>}</td>
                    <td className={cn(td, "pr-4 font-medium text-foreground sm:pr-5")}>{formatMoney(row.revenue)}</td>
                  </tr>
                ))}
              </tbody>
              {rows.length > 1 && (
                <tfoot>
                  <tr className="border-t border-border-strong text-right font-medium text-foreground">
                    <td className={cn(td, "pl-4 text-left sm:pl-5")}>Tổng</td>
                    <td className={td}>{formatInt(total.leads)}</td>
                    <td className={cn(td, "hidden @3xl:table-cell")}>{formatInt(total.contacted)}</td>
                    <td className={td}><span className="text-muted">—</span></td>
                    <td className={cn(td, "hidden @3xl:table-cell")}>{formatInt(total.booked)}</td>
                    <td className={td}><span className="inline-block w-12 text-right">{total.leads ? formatPercent((total.booked / total.leads) * 100) : "—"}</span></td>
                    <td className={cn(td, "hidden @3xl:table-cell")}>{formatInt(total.arrived)}</td>
                    <td className={td}><span className="inline-block w-12 text-right">{total.booked ? formatPercent((total.arrived / total.booked) * 100) : "—"}</span></td>
                    <td className={cn(td, "pr-4 sm:pr-5")}>{formatMoney(total.revenue)}</td>
                  </tr>
                </tfoot>
              )}
            </table>
          </div>
          {/* under sm: list rows */}
          <ul className="mt-3 divide-y divide-border border-t border-border sm:hidden">
            {rows.map((row) => (
              <li key={row.channel ?? "none"} className="px-4 py-3">
                <div className="flex items-baseline justify-between gap-3">
                  <p className="min-w-0 truncate text-sm font-medium text-foreground">{channelName(row.channel)}</p>
                  <p className="shrink-0 text-sm font-medium tabular-nums text-foreground">{formatMoney(row.revenue)}</p>
                </div>
                <p className="mt-0.5 text-xs text-muted tabular-nums">
                  {formatInt(row.leads)} lead · đặt {formatPercent(row.bookingRate)} · đến {row.booked > 0 ? formatPercent(row.showUpRate) : "—"}
                </p>
                <p className={cn("text-xs tabular-nums", row.avgFirstResponseMinutes !== null && row.avgFirstResponseMinutes > SLA_MINUTES ? "text-amber-700" : "text-muted")}>
                  Phản hồi TB {row.avgFirstResponseMinutes === null ? "—" : `${formatMinutes(row.avgFirstResponseMinutes)} phút`}
                </p>
              </li>
            ))}
          </ul>
        </>
      )}
    </Card>
  );
}

function OverviewSkeleton() {
  return (
    <div className="flex flex-col gap-3" aria-busy="true" aria-label="Đang tải tổng quan">
      <Skeleton className="h-4 w-56" />
      <div className="grid grid-cols-2 gap-px overflow-hidden rounded-2xl border border-border bg-border lg:grid-cols-4">
        {[0, 1, 2, 3].map((i) => (
          <div key={i} className="bg-surface p-4 sm:p-5">
            <Skeleton className="h-3 w-16" />
            <Skeleton className="mt-2 h-7 w-24" />
            <Skeleton className="mt-2 h-3 w-28" />
          </div>
        ))}
      </div>
      <div className="grid gap-3 lg:grid-cols-3">
        <Card className="p-5 lg:col-span-2"><Skeleton className="h-4 w-48" /><Skeleton className="mt-6 h-56 w-full" /></Card>
        <Card className="p-5"><Skeleton className="h-4 w-32" /><Skeleton className="mt-6 h-12 w-full" /><Skeleton className="mt-4 h-24 w-full" /></Card>
      </div>
    </div>
  );
}

