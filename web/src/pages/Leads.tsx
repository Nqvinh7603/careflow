import { useMemo, useState } from "react";
import { CalendarPlus, Clock3, PhoneCall, Plus, Sparkles } from "lucide-react";
import { api, ApiError, type Lead, type LeadStatus, type Priority } from "../lib/api";
import { channelName, formatDateTime, formatDuration, localInputToIso, minutesSince, timeAgo, toLocalInput } from "../lib/format";
import { useNow, usePoll } from "../lib/usePoll";
import { useIntegrations, isSimulated } from "../lib/integrations";
import { useReportStatus } from "../components/LiveStatus";
import { Badge, Banner, Button, Card, EmptyLine, ErrorState, Field, Modal, Panel, SimulatedBadge, Skeleton, Tabs, TextArea, TextInput, cn, useToast, type Tone } from "../components/ui";

type TabValue = "ALL" | LeadStatus;

const STATUS_LABEL: Record<LeadStatus, string> = { NEW: "Cần gọi", CONTACTED: "Đã gọi", BOOKED: "Đã đặt lịch", LOST: "Không thành" };
const STATUS_TONE: Record<LeadStatus, Tone> = { NEW: "primary", CONTACTED: "neutral", BOOKED: "success", LOST: "neutral" };
const PRIORITY_RANK: Record<Priority, number> = { HOT: 0, WARM: 1, COLD: 2 };
const PRIORITY_LABEL: Record<Priority, string> = { HOT: "Nóng", WARM: "Ấm", COLD: "Lạnh" };
const PRIORITY_TONE: Record<Priority, Tone> = { HOT: "error", WARM: "warning", COLD: "neutral" };
const STATUS_ORDER: Record<LeadStatus, number> = { NEW: 0, CONTACTED: 1, BOOKED: 2, LOST: 3 };

/** NEW first; inside NEW by AI priority (HOT > WARM > COLD > none) then oldest first; the rest newest first. */
export function sortLeads(leads: Lead[]): Lead[] {
  return [...leads].sort((a, b) => {
    const byStatus = STATUS_ORDER[a.status] - STATUS_ORDER[b.status];
    if (byStatus !== 0) return byStatus;
    const ta = new Date(a.createdAt).getTime();
    const tb = new Date(b.createdAt).getTime();
    if (a.status === "NEW") {
      const pa = a.priority ? PRIORITY_RANK[a.priority] : 3;
      const pb = b.priority ? PRIORITY_RANK[b.priority] : 3;
      if (pa !== pb) return pa - pb;
      return ta - tb;
    }
    return tb - ta;
  });
}

function initialTab(): TabValue {
  const match = window.location.hash.match(/status=(NEW|CONTACTED|BOOKED|LOST|ALL)/);
  return (match?.[1] as TabValue) ?? "ALL";
}

export function Leads() {
  const poll = usePoll(() => api.leads(), 5000);
  useReportStatus(poll.updatedAt, poll.error);
  const now = useNow(15000);
  const toast = useToast();
  const [tab, setTab] = useState<TabValue>(initialTab);
  const [onlyOverdue, setOnlyOverdue] = useState(false);
  const [booking, setBooking] = useState<Lead | null>(null);
  const [panelMode, setPanelMode] = useState<null | "landing" | "facebook">(null);
  const [busyId, setBusyId] = useState<number | null>(null);

  const leads = poll.data ?? [];
  const hasAi = leads.some((lead) => "priority" in lead || "aiSummary" in lead || "triageStatus" in lead);
  const counts = useMemo(() => {
    const c: Record<TabValue, number> = { ALL: leads.length, NEW: 0, CONTACTED: 0, BOOKED: 0, LOST: 0 };
    leads.forEach((lead) => (c[lead.status] += 1));
    return c;
  }, [leads]);
  const overdueCount = leads.filter((lead) => lead.overdue).length;

  const visible = useMemo(() => {
    let list = tab === "ALL" ? leads : leads.filter((lead) => lead.status === tab);
    if (onlyOverdue) list = list.filter((lead) => lead.overdue);
    return sortLeads(list);
  }, [leads, tab, onlyOverdue]);

  const markContacted = async (lead: Lead) => {
    setBusyId(lead.id);
    try {
      await api.markContacted(lead.id);
      toast({ tone: "success", title: `Đã ghi nhận gọi ${lead.fullName}` });
      await poll.reload();
    } catch (error) {
      toast({ tone: "error", title: "Không cập nhật được lead", description: (error as Error).message });
    } finally {
      setBusyId(null);
    }
  };

  const tabs = [
    { value: "ALL" as const, label: "Tất cả", count: counts.ALL },
    { value: "NEW" as const, label: STATUS_LABEL.NEW, count: counts.NEW },
    { value: "CONTACTED" as const, label: STATUS_LABEL.CONTACTED, count: counts.CONTACTED },
    { value: "BOOKED" as const, label: STATUS_LABEL.BOOKED, count: counts.BOOKED },
    { value: "LOST" as const, label: STATUS_LABEL.LOST, count: counts.LOST },
  ];

  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-col gap-3 lg:flex-row lg:items-center">
        <div className="min-w-0 flex-1">
          <Tabs items={tabs} value={tab} onChange={setTab} label="Lọc lead theo trạng thái" />
        </div>
        <div className="grid grid-cols-2 gap-2 sm:flex">
          <Button icon={FacebookGlyph} onClick={() => setPanelMode("facebook")}>
            <span className="sm:hidden">Lead Facebook</span>
            <span className="hidden sm:inline">Mô phỏng lead Facebook</span>
          </Button>
          <Button variant="primary" icon={Plus} onClick={() => setPanelMode("landing")}>Gửi lead thử</Button>
        </div>
      </div>

      <Card>
        <div className="flex flex-wrap items-center gap-x-3 gap-y-2 border-b border-border px-4 py-3 sm:px-5">
          <p className="min-w-0 flex-1 text-sm text-muted">
            {poll.data ? (
              <>
                {visible.length} lead<span className="hidden sm:inline">{tab === "ALL" ? " · chưa gọi xếp trước, theo ưu tiên AI rồi theo thời gian chờ" : tab === "NEW" ? " · xếp theo ưu tiên AI rồi lead chờ lâu nhất" : " · mới nhất trước"}</span>
              </>
            ) : (
              <Skeleton className="h-4 w-48" />
            )}
          </p>
          <button
            type="button"
            aria-pressed={onlyOverdue}
            onClick={() => setOnlyOverdue((v) => !v)}
            className={cn(
              "inline-flex h-8 cursor-pointer items-center gap-1.5 rounded-full border px-3 text-xs font-medium outline-hidden transition-colors",
              onlyOverdue ? "border-amber-300 bg-amber-50 text-amber-800" : "border-border-strong text-foreground/80 hover:bg-button-hover",
            )}
          >
            <Clock3 className="size-3.5" aria-hidden />
            Quá 15 phút
            <span className="tabular-nums">{overdueCount}</span>
          </button>
        </div>

        {poll.isLoading ? (
          <LeadSkeleton />
        ) : !poll.data ? (
          <ErrorState error={poll.error ?? new Error("Không rõ lỗi")} onRetry={poll.reload} />
        ) : visible.length === 0 ? (
          <EmptyLine>
            {leads.length === 0
              ? "Chưa có lead nào. Gửi một lead thử hoặc tạo dữ liệu mẫu ở Tổng quan."
              : onlyOverdue
                ? "Không có lead nào quá 15 phút ở mục này."
                : `Không có lead nào ở mục ${tabs.find((t) => t.value === tab)?.label.toLowerCase()}.`}
            {(onlyOverdue || tab !== "ALL") && leads.length > 0 && (
              <>
                {" "}
                <button type="button" className="cursor-pointer font-medium text-foreground underline-offset-4 hover:underline" onClick={() => { setOnlyOverdue(false); setTab("ALL"); }}>
                  Xem tất cả
                </button>
              </>
            )}
          </EmptyLine>
        ) : (
          <ul className="divide-y divide-border">
            {visible.map((lead) => (
              <LeadRow key={lead.id} lead={lead} now={now} hasAi={hasAi} showStatus={tab === "ALL"} busy={busyId === lead.id} onContacted={() => markContacted(lead)} onBook={() => setBooking(lead)} />
            ))}
          </ul>
        )}
      </Card>

      <BookModal lead={booking} onClose={() => setBooking(null)} onDone={poll.reload} />
      <TestLeadPanel mode={panelMode} onModeChange={setPanelMode} onDone={poll.reload} services={[...new Set(leads.map((l) => l.service).filter(Boolean) as string[])]} />
    </div>
  );
}

function FacebookGlyph({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 24 24" className={className} fill="currentColor" aria-hidden>
      <path d="M13.5 21v-7.5h2.6l.4-3h-3V8.6c0-.9.3-1.5 1.5-1.5h1.6V4.4c-.3 0-1.2-.1-2.3-.1-2.3 0-3.9 1.4-3.9 4v2.2H7.8v3h2.6V21h3.1z" />
    </svg>
  );
}

function LeadRow({ lead, now, hasAi, showStatus, busy, onContacted, onBook }: { lead: Lead; now: number; hasAi: boolean; showStatus: boolean; busy: boolean; onContacted: () => void; onBook: () => void }) {
  const waited = minutesSince(lead.createdAt, now);
  const source = [channelName(lead.utmSource), lead.utmCampaign].filter(Boolean).join(" / ");
  const aiServiceDiffers = lead.aiService && lead.aiService !== lead.service;

  return (
    <li className="flex flex-col gap-3 px-4 py-4 sm:px-5 md:flex-row md:items-start">
      {hasAi && (
        <div className="hidden w-16 shrink-0 pt-0.5 md:flex">
          {lead.priority ? (
            <Badge tone={PRIORITY_TONE[lead.priority]} dot title={`AI xếp ưu tiên ${lead.priority}`}>{PRIORITY_LABEL[lead.priority]}</Badge>
          ) : lead.triageStatus === "PENDING" ? (
            <Badge tone="neutral" title="AI đang đọc lời nhắn của khách">Đang xếp</Badge>
          ) : (
            <span className="text-xs text-muted" title={lead.triageStatus === "FAILED" ? "AI không phân loại được lead này" : "Chưa có ưu tiên"}>—</span>
          )}
        </div>
      )}

      <div className="min-w-0 flex-1">
        <div className="flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1">
          {hasAi && lead.priority && (
            <span className="md:hidden">
              <Badge tone={PRIORITY_TONE[lead.priority]} dot>{PRIORITY_LABEL[lead.priority]}</Badge>
            </span>
          )}
          <p className="min-w-0 truncate text-sm font-medium text-foreground">{lead.fullName}</p>
          <span className="shrink-0 text-sm tabular-nums text-muted">{lead.phone}</span>
          {(showStatus || lead.overdue) && (
            <span className="flex basis-full gap-2 sm:basis-auto">
              {showStatus && <Badge tone={STATUS_TONE[lead.status]}>{STATUS_LABEL[lead.status]}</Badge>}
              {lead.overdue && (
                <Badge tone="warning" title="Lead mới chưa được gọi sau 15 phút">
                  <Clock3 className="size-3" aria-hidden />
                  Chờ {formatDuration(waited)}
                </Badge>
              )}
            </span>
          )}
        </div>
        <p className="mt-1 text-xs text-muted">
          <span className="block sm:inline">
            <span className="text-foreground/80">{lead.service ?? "Chưa rõ dịch vụ"}</span> · {source || "Không rõ nguồn"}
          </span>
          <span aria-hidden className="hidden sm:inline"> · </span>
          <span className="block sm:inline">
            {lead.consultant ?? "Chưa giao"} · <span title={formatDateTime(lead.createdAt)}>{timeAgo(lead.createdAt, now)}</span>
            {lead.firstContactedAt && <> · gọi sau {formatDuration((new Date(lead.firstContactedAt).getTime() - new Date(lead.createdAt).getTime()) / 60000)}</>}
          </span>
        </p>

        {(lead.aiSummary || lead.message || aiServiceDiffers || lead.triageStatus === "PENDING") && (
          <div className="mt-2 flex min-w-0 gap-2 rounded-xl bg-background px-3 py-2">
            <Sparkles className="mt-0.5 size-3.5 shrink-0 text-primary" aria-hidden />
            <div className="min-w-0 text-sm text-pretty">
              {lead.aiSummary ? (
                <p className="text-foreground">{lead.aiSummary}</p>
              ) : lead.triageStatus === "PENDING" ? (
                <p className="text-muted">AI đang đọc lời nhắn của khách…</p>
              ) : lead.message ? (
                <p className="text-foreground/80">“{lead.message}”</p>
              ) : null}
              {aiServiceDiffers && <p className="mt-0.5 text-xs text-muted">AI nhận ra dịch vụ: <span className="font-medium text-foreground">{lead.aiService}</span></p>}
              {lead.aiSummary && lead.message && <p className="mt-0.5 line-clamp-2 text-xs text-muted" title={lead.message}>Khách viết: “{lead.message}”</p>}
            </div>
          </div>
        )}
      </div>

      {(lead.status === "NEW" || lead.status === "CONTACTED") && (
        <div className="flex shrink-0 gap-2 md:pt-0">
          {lead.status === "NEW" && (
            <Button size="sm" icon={PhoneCall} isLoading={busy} onClick={onContacted}>Đã gọi</Button>
          )}
          <Button size="sm" icon={CalendarPlus} onClick={onBook}>Đặt lịch</Button>
        </div>
      )}
    </li>
  );
}

function LeadSkeleton() {
  return (
    <ul className="divide-y divide-border" aria-busy="true" aria-label="Đang tải lead">
      {[0, 1, 2, 3, 4].map((i) => (
        <li key={i} className="flex items-start gap-3 px-4 py-4 sm:px-5">
          <div className="min-w-0 flex-1">
            <Skeleton className="h-4 w-56" />
            <Skeleton className="mt-2 h-3 w-80 max-w-full" />
          </div>
          <Skeleton className="hidden h-8 w-40 md:block" />
        </li>
      ))}
    </ul>
  );
}

/* ---------- Book an appointment ---------- */

function defaultSlot() {
  const date = new Date();
  date.setDate(date.getDate() + 1);
  date.setHours(9, 0, 0, 0);
  return toLocalInput(date);
}

function BookModal({ lead, onClose, onDone }: { lead: Lead | null; onClose: () => void; onDone: () => Promise<void> }) {
  const toast = useToast();
  const [value, setValue] = useState(defaultSlot);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [shownLead, setShownLead] = useState<Lead | null>(null);
  if (lead && lead !== shownLead) {
    setShownLead(lead);
    setValue(defaultSlot());
    setError(null);
  }
  const target = lead ?? shownLead;

  const submit = async () => {
    if (!target) return;
    if (!value) return setError("Chọn ngày giờ hẹn");
    if (new Date(value).getTime() < Date.now()) return setError("Giờ hẹn đã qua, chọn một giờ sau bây giờ");
    setSaving(true);
    try {
      await api.book(target.id, localInputToIso(value));
      toast({ tone: "success", title: `Đã đặt lịch cho ${target.fullName}`, description: `${formatDateTime(localInputToIso(value))} · tin xác nhận và nhắc lịch đã vào hàng gửi` });
      onClose();
      await onDone();
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={Boolean(lead)}
      onClose={onClose}
      title="Đặt lịch hẹn"
      description={target ? `${target.fullName} · ${target.phone} · ${target.service ?? "Chưa rõ dịch vụ"}` : undefined}
      footer={
        <>
          <Button size="form" onClick={onClose}>Huỷ</Button>
          <Button size="form" variant="primary" isLoading={saving} onClick={submit}>Đặt lịch</Button>
        </>
      }
    >
      <form
        onSubmit={(event) => {
          event.preventDefault();
          void submit();
        }}
        className="pb-2"
      >
        <Field label="Ngày giờ hẹn" htmlFor="book-at" error={error} hint="Khách nhận tin xác nhận ngay, nhắc lịch trước 24 giờ và 2 giờ" required>
          <TextInput id="book-at" type="datetime-local" value={value} min={toLocalInput(new Date())} aria-invalid={Boolean(error) || undefined} onChange={(event) => { setValue(event.target.value); setError(null); }} />
        </Field>
      </form>
    </Modal>
  );
}

/* ---------- Send a test lead / simulate Facebook Lead Ads ---------- */

const DEFAULT_SERVICES = ["Trẻ hoá da", "Trị mụn", "Triệt lông", "Nâng cơ HIFU", "Trị nám"];
const PHONE_RE = /^(\+?84|0)\d{9,10}$/;

interface FormState {
  fullName: string;
  phone: string;
  service: string;
  landingUrl: string;
  message: string;
}

const emptyForm = (): FormState => ({
  fullName: "",
  phone: "",
  service: "Trẻ hoá da",
  landingUrl: "https://clinic.example.vn/tre-hoa-da?utm_source=facebook&utm_campaign=thang11",
  message: "",
});

function TestLeadPanel({ mode, onModeChange, onDone, services }: { mode: null | "landing" | "facebook"; onModeChange: (mode: null | "landing" | "facebook") => void; onDone: () => Promise<void>; services: string[] }) {
  const toast = useToast();
  const { items } = useIntegrations();
  const [form, setForm] = useState<FormState>(emptyForm);
  const [errors, setErrors] = useState<Partial<Record<keyof FormState | "form", string>>>({});
  const [saving, setSaving] = useState(false);
  const [fbUnsupported, setFbUnsupported] = useState(false);
  const [lastMode, setLastMode] = useState<"landing" | "facebook">("landing");
  if (mode && mode !== lastMode) setLastMode(mode);
  const current = mode ?? lastMode;
  const fbSimulated = isSimulated(items, "facebook_leads");

  const set = (key: keyof FormState) => (event: { target: { value: string } }) => {
    setForm((f) => ({ ...f, [key]: event.target.value }));
    setErrors((e) => ({ ...e, [key]: undefined, form: undefined }));
  };

  const validate = () => {
    const next: typeof errors = {};
    if (!form.fullName.trim()) next.fullName = "Nhập họ tên khách";
    const phone = form.phone.replace(/[\s.-]/g, "");
    if (!phone) next.phone = "Nhập số điện thoại";
    else if (!PHONE_RE.test(phone)) next.phone = "Số điện thoại Việt Nam 10 số, ví dụ 0912 345 678";
    if (!form.service.trim()) next.service = "Nhập dịch vụ khách quan tâm";
    if (current === "landing") {
      try {
        const url = new URL(form.landingUrl);
        if (!url.searchParams.get("utm_source")) next.landingUrl = "Thêm utm_source để biết lead đến từ kênh nào";
      } catch {
        next.landingUrl = "Link chưa đúng, cần bắt đầu bằng https://";
      }
    }
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const submit = async () => {
    if (!validate()) return;
    setSaving(true);
    const phone = form.phone.replace(/[\s.-]/g, "");
    const message = form.message.trim() || undefined;
    try {
      if (current === "facebook") {
        const result = await api.facebookLead({ fullName: form.fullName.trim(), phone, service: form.service.trim(), message });
        toast({ tone: "success", title: result?.duplicate ? "Số này đã có lead, không tạo trùng" : `Đã nhận lead Facebook #${result?.leadId}`, description: "Lead vào hàng đợi, tư vấn viên được báo qua Zalo OA" });
      } else {
        const result = await api.testLead({ fullName: form.fullName.trim(), phone, service: form.service.trim(), landingUrl: form.landingUrl.trim(), message });
        toast({ tone: "success", title: result.duplicate ? "Số này đã có lead, không tạo trùng" : `Đã nhận lead #${result.leadId}`, description: "Lead vào hàng đợi, tư vấn viên được báo qua Zalo OA" });
      }
      setForm(emptyForm());
      onModeChange(null);
      await onDone();
    } catch (error) {
      if (current === "facebook" && error instanceof ApiError && [404, 405, 501].includes(error.status)) {
        setFbUnsupported(true);
      } else {
        setErrors({ form: (error as Error).message });
      }
    } finally {
      setSaving(false);
    }
  };

  const serviceOptions = [...new Set([...services, ...DEFAULT_SERVICES])];

  return (
    <Panel
      open={mode !== null}
      onClose={() => onModeChange(null)}
      title={current === "facebook" ? "Mô phỏng lead Facebook" : "Gửi lead thử"}
      description={
        current === "facebook"
          ? "Giả một sự kiện webhook từ Facebook Lead Ads, như khi khách điền form quảng cáo."
          : "Giả một khách điền form trên landing page. Nguồn và chiến dịch đọc từ utm trong link."
      }
      footer={
        <>
          <Button size="form" onClick={() => onModeChange(null)}>Huỷ</Button>
          <Button size="form" variant="primary" isLoading={saving} disabled={current === "facebook" && fbUnsupported} onClick={submit}>
            {current === "facebook" ? "Gửi lead Facebook" : "Gửi lead"}
          </Button>
        </>
      }
    >
      <form
        className="flex flex-col gap-5"
        onSubmit={(event) => {
          event.preventDefault();
          void submit();
        }}
      >
        <div role="radiogroup" aria-label="Nguồn lead" className="grid grid-cols-2 gap-1 rounded-xl bg-foreground/5 p-1">
          {(["landing", "facebook"] as const).map((value) => (
            <button
              key={value}
              type="button"
              role="radio"
              aria-checked={current === value}
              onClick={() => onModeChange(value)}
              className={cn(
                "h-9 cursor-pointer rounded-lg text-sm font-medium outline-hidden transition-colors",
                current === value ? "bg-surface text-foreground shadow-[0_0_0_1px_rgb(0_0_0/0.04),0_1px_2px_rgb(0_0_0/0.06)]" : "text-foreground/70 hover:text-foreground",
              )}
            >
              {value === "landing" ? "Landing page" : "Facebook Lead Ads"}
            </button>
          ))}
        </div>

        {current === "facebook" && fbUnsupported && (
          <Banner tone="warning">Máy chủ này chưa có API mô phỏng Facebook Lead Ads. Dùng “Landing page” với utm_source=facebook trong lúc chờ.</Banner>
        )}
        {current === "facebook" && !fbUnsupported && (
          <p className="flex flex-wrap items-center gap-2 text-xs text-muted">
            {fbSimulated === false ? <Badge tone="success">Đang nối Graph API</Badge> : <SimulatedBadge />} Máy chủ tự tạo sự kiện webhook, không cần quảng cáo thật.
          </p>
        )}
        {errors.form && <Banner tone="error">{errors.form}</Banner>}

        <Field label="Họ tên" htmlFor="lead-name" error={errors.fullName} required>
          <TextInput id="lead-name" autoComplete="off" placeholder="Nguyễn Thị Phương Thảo" value={form.fullName} onChange={set("fullName")} aria-invalid={Boolean(errors.fullName) || undefined} />
        </Field>
        <Field label="Số điện thoại" htmlFor="lead-phone" error={errors.phone} hint="Số kết thúc bằng 9 làm ZNS giả lỗi, để xem gửi lại và chuyển sang SMS" required>
          <TextInput id="lead-phone" inputMode="tel" autoComplete="off" placeholder="0912 345 678" value={form.phone} onChange={set("phone")} aria-invalid={Boolean(errors.phone) || undefined} />
        </Field>
        <Field label="Dịch vụ quan tâm" htmlFor="lead-service" error={errors.service} required>
          <TextInput id="lead-service" list="lead-services" value={form.service} onChange={set("service")} aria-invalid={Boolean(errors.service) || undefined} />
          <datalist id="lead-services">
            {serviceOptions.map((service) => <option key={service} value={service} />)}
          </datalist>
        </Field>
        {current === "landing" && (
          <Field label="Link landing page" htmlFor="lead-url" error={errors.landingUrl} hint="utm_source là kênh, utm_campaign là chiến dịch" required>
            <TextInput id="lead-url" inputMode="url" value={form.landingUrl} onChange={set("landingUrl")} aria-invalid={Boolean(errors.landingUrl) || undefined} />
          </Field>
        )}
        <Field label="Lời nhắn của khách" htmlFor="lead-message" hint="AI đọc lời nhắn để xếp ưu tiên và tóm tắt cho tư vấn viên">
          <TextArea id="lead-message" rows={4} placeholder="Em muốn hỏi giá gói trẻ hoá da 5 buổi, cuối tuần có làm không ạ?" value={form.message} onChange={set("message")} />
        </Field>
      </form>
    </Panel>
  );
}
