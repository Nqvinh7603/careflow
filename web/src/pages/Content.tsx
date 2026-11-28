import { useMemo, useState } from "react";
import { Check, Pencil, Sparkles, X } from "lucide-react";
import { api, type Platform, type Post, type PostStatus } from "../lib/api";
import { formatDateTime, localInputToIso, platformName, PLATFORM_NAMES, toLocalInput } from "../lib/format";
import { usePoll } from "../lib/usePoll";
import { isSimulated, publisherCapability, useIntegrations } from "../lib/integrations";
import { useReportStatus } from "../components/LiveStatus";
import { Badge, Button, Card, CardHeader, EmptyLine, ErrorState, Field, Modal, SimulatedBadge, Skeleton, Tabs, TextArea, TextInput, cn, useToast, type Tone } from "../components/ui";

const PLATFORMS = Object.keys(PLATFORM_NAMES) as Platform[];
type TabValue = "ALL" | PostStatus;

const STATUS_LABEL: Record<PostStatus, string> = { DRAFT: "Nháp", APPROVED: "Đã duyệt", PUBLISHED: "Đã đăng", REJECTED: "Từ chối" };
const STATUS_TONE: Record<PostStatus, Tone> = { DRAFT: "warning", APPROVED: "primary", PUBLISHED: "success", REJECTED: "neutral" };
const statusLabel = (s: string) => STATUS_LABEL[s as PostStatus] ?? s;
const statusTone = (s: string) => STATUS_TONE[s as PostStatus] ?? "neutral";

function generatedByLabel(value: string | null) {
  if (!value) return "Không rõ";
  const v = value.toLowerCase();
  if (v.startsWith("claude")) return "Claude";
  if (v === "template") return "mẫu caption";
  return value;
}

export function Content() {
  const poll = usePoll(() => api.posts(), 5000);
  useReportStatus(poll.updatedAt, poll.error);
  const [tab, setTab] = useState<TabValue>("DRAFT");
  const [approving, setApproving] = useState<Post | null>(null);

  const posts = poll.data ?? [];
  const counts = useMemo(() => {
    const c: Record<string, number> = { ALL: posts.length, DRAFT: 0, APPROVED: 0, PUBLISHED: 0, REJECTED: 0 };
    posts.forEach((p) => (c[p.status] = (c[p.status] ?? 0) + 1));
    return c;
  }, [posts]);
  const visible = useMemo(() => [...(tab === "ALL" ? posts : posts.filter((p) => p.status === tab))].sort((a, b) => b.id - a.id), [posts, tab]);

  const tabs = (["DRAFT", "APPROVED", "PUBLISHED", "REJECTED"] as const).map((value) => ({ value, label: STATUS_LABEL[value], count: counts[value] }));

  return (
    <div className="grid gap-3 xl:grid-cols-[22rem_minmax(0,1fr)] xl:items-start">
      <Composer onCreated={async () => { setTab("DRAFT"); await poll.reload(); }} />

      <div className="flex min-w-0 flex-col gap-3">
        <Tabs items={[...tabs, { value: "ALL" as const, label: "Tất cả", count: counts.ALL }]} value={tab} onChange={setTab} label="Lọc bài theo trạng thái" />
        {poll.isLoading ? (
          <div className="grid gap-3 2xl:grid-cols-2">
            {[0, 1].map((i) => (
              <Card key={i} className="p-5">
                <Skeleton className="h-4 w-40" />
                <Skeleton className="mt-4 h-16 w-full" />
                <Skeleton className="mt-3 h-3 w-2/3" />
              </Card>
            ))}
          </div>
        ) : !poll.data ? (
          <Card><ErrorState error={poll.error ?? new Error("Không rõ lỗi")} onRetry={poll.reload} /></Card>
        ) : visible.length === 0 ? (
          <Card>
            <EmptyLine>
              {posts.length === 0
                ? "Chưa có bài nào. Viết một brief bên cạnh để AI soạn bản nháp cho từng nền tảng."
                : tab === "DRAFT"
                  ? "Không còn bản nháp nào chờ duyệt."
                  : `Chưa có bài nào ở mục ${statusLabel(tab).toLowerCase()}.`}
            </EmptyLine>
          </Card>
        ) : (
          <div className="grid gap-3 2xl:grid-cols-2">
            {visible.map((post) => (
              <PostCard key={post.id} post={post} onApprove={() => setApproving(post)} onChanged={poll.reload} />
            ))}
          </div>
        )}
      </div>

      <ApproveModal post={approving} onClose={() => setApproving(null)} onDone={poll.reload} />
    </div>
  );
}

/* ---------- Brief → drafts ---------- */

function Composer({ onCreated }: { onCreated: () => Promise<void> }) {
  const toast = useToast();
  const { items } = useIntegrations();
  const aiSimulated = isSimulated(items, "ai");
  const [brief, setBrief] = useState("");
  const [platforms, setPlatforms] = useState<Platform[]>(["FACEBOOK", "INSTAGRAM", "TIKTOK"]);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const toggle = (platform: Platform) => {
    setPlatforms((list) => (list.includes(platform) ? list.filter((p) => p !== platform) : [...list, platform]));
    setError(null);
  };

  const submit = async () => {
    if (brief.trim().length < 10) return setError("Viết brief dài hơn một chút: dịch vụ, ưu đãi, đối tượng");
    if (platforms.length === 0) return setError("Chọn ít nhất một nền tảng");
    setSaving(true);
    try {
      const result = await api.createDrafts(brief.trim(), platforms);
      toast({ tone: "success", title: `Đã tạo ${result?.postIds?.length ?? platforms.length} bản nháp`, description: "Sửa và duyệt từng bài trước khi đăng" });
      setBrief("");
      await onCreated();
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <Card className="xl:sticky xl:top-20">
      <CardHeader
        title="Soạn bài bằng AI"
        description="Một brief, mỗi nền tảng một caption riêng."
        actions={aiSimulated === true ? <SimulatedBadge label="Mẫu caption" title="Máy chủ chưa có Claude API key: caption viết bằng mẫu có sẵn" /> : undefined}
      />
      <form
        className="flex flex-col gap-4 p-4 sm:p-5"
        onSubmit={(event) => {
          event.preventDefault();
          void submit();
        }}
      >
        <Field label="Brief" htmlFor="brief" error={error} required>
          <TextArea id="brief" rows={5} placeholder="Ưu đãi trẻ hoá da tháng 12: giảm 30% gói 5 buổi cho khách mới, đặt trước 15/12" value={brief} onChange={(e) => { setBrief(e.target.value); setError(null); }} aria-invalid={Boolean(error) || undefined} />
        </Field>
        <fieldset>
          <legend className="text-sm font-medium text-foreground">Nền tảng</legend>
          <div className="mt-2 grid grid-cols-2 gap-2 sm:grid-cols-3 xl:grid-cols-2">
            {PLATFORMS.map((platform) => {
              const checked = platforms.includes(platform);
              return (
                <label
                  key={platform}
                  className={cn(
                    "flex h-9 min-w-0 cursor-pointer items-center gap-2 rounded-full border px-3 text-sm whitespace-nowrap transition-colors has-focus-visible:ring-2 has-focus-visible:ring-focus",
                    checked ? "border-primary/40 bg-primary-light text-primary" : "border-border-strong text-foreground/80 hover:bg-button-hover",
                  )}
                >
                  <input type="checkbox" className="sr-only" checked={checked} onChange={() => toggle(platform)} />
                  <span aria-hidden className={cn("grid size-4 place-items-center rounded-[5px] border", checked ? "border-primary bg-primary text-primary-foreground" : "border-foreground/30")}>
                    {checked && <Check className="size-3" strokeWidth={3} />}
                  </span>
                  {PLATFORM_NAMES[platform]}
                </label>
              );
            })}
          </div>
        </fieldset>
        <Button type="submit" size="form" variant="primary" icon={Sparkles} isLoading={saving} className="w-full sm:w-auto sm:self-start">
          Tạo {platforms.length > 0 ? platforms.length : ""} bản nháp
        </Button>
      </form>
    </Card>
  );
}

/* ---------- Post card ---------- */

function PostCard({ post, onApprove, onChanged }: { post: Post; onApprove: () => void; onChanged: () => Promise<void> }) {
  const toast = useToast();
  const { items } = useIntegrations();
  const socialSimulated = isSimulated(items, publisherCapability(post.platform));
  const [editing, setEditing] = useState(false);
  const [caption, setCaption] = useState(post.caption);
  const [hashtags, setHashtags] = useState(post.hashtags ?? "");
  const [busy, setBusy] = useState<null | "save" | "reject">(null);
  const isDraft = post.status === "DRAFT";
  const tags = (post.hashtags ?? "").split(/\s+/).filter(Boolean);

  const save = async () => {
    if (!caption.trim()) return toast({ tone: "error", title: "Caption không được để trống" });
    setBusy("save");
    try {
      const normalized = hashtags.split(/[\s,]+/).filter(Boolean).map((t) => (t.startsWith("#") ? t : `#${t}`)).join(" ");
      await api.updatePost(post.id, caption.trim(), normalized);
      toast({ tone: "success", title: "Đã lưu bản nháp" });
      setEditing(false);
      await onChanged();
    } catch (error) {
      toast({ tone: "error", title: "Không lưu được", description: (error as Error).message });
    } finally {
      setBusy(null);
    }
  };

  const reject = async () => {
    setBusy("reject");
    try {
      await api.rejectPost(post.id);
      toast({ tone: "success", title: `Đã từ chối bài ${platformName(post.platform)}` });
      await onChanged();
    } catch (error) {
      toast({ tone: "error", title: "Không từ chối được", description: (error as Error).message });
    } finally {
      setBusy(null);
    }
  };

  return (
    <Card className="flex flex-col">
      <div className="flex flex-wrap items-center gap-2 px-4 pt-4 sm:px-5">
        <p className="text-sm font-semibold text-foreground">{platformName(post.platform)}</p>
        <Badge tone={statusTone(post.status)}>{statusLabel(post.status)}</Badge>
        <span className="ml-auto text-xs text-muted">#{post.id} · viết bởi {generatedByLabel(post.generatedBy)}</span>
      </div>
      <p className="mt-1 line-clamp-1 px-4 text-xs text-muted sm:px-5" title={post.brief}>Brief: {post.brief}</p>

      {editing ? (
        <div className="flex flex-col gap-4 px-4 pt-4 sm:px-5">
          <Field label="Caption" htmlFor={`caption-${post.id}`}>
            <TextArea id={`caption-${post.id}`} rows={7} value={caption} onChange={(e) => setCaption(e.target.value)} />
          </Field>
          <Field label="Hashtag" htmlFor={`tags-${post.id}`} hint="Cách nhau bằng dấu cách, dấu # tự thêm">
            <TextInput id={`tags-${post.id}`} value={hashtags} onChange={(e) => setHashtags(e.target.value)} />
          </Field>
        </div>
      ) : (
        <div className="px-4 pt-3 sm:px-5">
          <p className="line-clamp-[8] text-sm leading-relaxed whitespace-pre-line text-foreground text-pretty">{post.caption}</p>
          {tags.length > 0 && <p className="mt-2 text-sm text-primary [overflow-wrap:anywhere]">{tags.join(" ")}</p>}
        </div>
      )}

      <div className="mt-auto pt-4">
        {(post.status === "APPROVED" || post.status === "PUBLISHED") && (
          <p className="flex flex-wrap items-center gap-x-2 gap-y-1 border-t border-border px-4 py-3 text-xs text-muted sm:px-5">
            {post.status === "APPROVED" && <>{post.scheduledAt ? <>Hẹn đăng {formatDateTime(post.scheduledAt)}</> : "Đăng ở lượt chạy kế tiếp"}</>}
            {post.status === "PUBLISHED" && (
              <>
                Đăng {formatDateTime(post.publishedAt)}
                {post.externalPostId && (
                  <>
                    {" · "}mã bài <span className="font-mono text-foreground">{post.externalPostId}</span>
                  </>
                )}
                {socialSimulated !== false && <SimulatedBadge label="Đăng giả" title="Bài không lên mạng xã hội thật, mã bài do bộ đăng giả tạo" />}
              </>
            )}
          </p>
        )}
        {isDraft && (
          <div className="flex flex-wrap justify-end gap-2 border-t border-border px-4 py-3 sm:px-5">
            {editing ? (
              <>
                <Button size="sm" onClick={() => { setEditing(false); setCaption(post.caption); setHashtags(post.hashtags ?? ""); }}>Huỷ</Button>
                <Button size="sm" variant="primary" isLoading={busy === "save"} onClick={save}>Lưu</Button>
              </>
            ) : (
              <>
                <Button size="sm" icon={Pencil} className="mr-auto" onClick={() => { setCaption(post.caption); setHashtags(post.hashtags ?? ""); setEditing(true); }}>Sửa</Button>
                <Button size="sm" icon={X} isLoading={busy === "reject"} onClick={reject}>Từ chối</Button>
                <Button size="sm" variant="primary" icon={Check} onClick={onApprove}>Duyệt</Button>
              </>
            )}
          </div>
        )}
      </div>
    </Card>
  );
}

/* ---------- Approve with optional publish time ---------- */

function ApproveModal({ post, onClose, onDone }: { post: Post | null; onClose: () => void; onDone: () => Promise<void> }) {
  const toast = useToast();
  const [when, setWhen] = useState<"now" | "later">("now");
  const [at, setAt] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [shown, setShown] = useState<Post | null>(null);
  if (post && post !== shown) {
    setShown(post);
    setWhen("now");
    const d = new Date();
    d.setHours(d.getHours() + 2, 0, 0, 0);
    setAt(toLocalInput(d));
    setError(null);
  }
  const target = post ?? shown;

  const submit = async () => {
    if (!target) return;
    if (when === "later") {
      if (!at) return setError("Chọn giờ đăng");
      if (new Date(at).getTime() < Date.now()) return setError("Giờ đăng đã qua");
    }
    setSaving(true);
    try {
      await api.approvePost(target.id, when === "later" ? localInputToIso(at) : undefined);
      toast({ tone: "success", title: when === "later" ? `Đã duyệt, hẹn đăng ${formatDateTime(localInputToIso(at))}` : "Đã duyệt, bài sẽ đăng ở lượt chạy kế tiếp" });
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
      open={Boolean(post)}
      onClose={onClose}
      title={`Duyệt bài ${target ? platformName(target.platform) : ""}`}
      description="Bài đã duyệt không sửa được nữa."
      footer={
        <>
          <Button size="form" onClick={onClose}>Huỷ</Button>
          <Button size="form" variant="primary" isLoading={saving} onClick={submit}>Duyệt bài</Button>
        </>
      }
    >
      <div role="radiogroup" aria-label="Thời điểm đăng" className="flex flex-col gap-2 pb-2">
        {(["now", "later"] as const).map((value) => (
          <label key={value} className={cn("flex cursor-pointer items-start gap-3 rounded-xl border px-4 py-3 transition-colors", when === value ? "border-focus ring-2 ring-focus" : "border-border-strong hover:bg-surface-hover")}>
            <input type="radio" name="when" className="mt-0.5 size-4 accent-[var(--primary)]" checked={when === value} onChange={() => { setWhen(value); setError(null); }} />
            <span className="min-w-0 flex-1">
              <span className="block text-sm font-medium text-foreground">{value === "now" ? "Đăng ngay" : "Hẹn giờ đăng"}</span>
              <span className="block text-xs text-muted">{value === "now" ? "Bộ đăng bài chạy mỗi phút" : "Chọn ngày giờ bài lên"}</span>
              {value === "later" && when === "later" && (
                <span className="mt-3 block">
                  <TextInput type="datetime-local" aria-label="Giờ đăng" value={at} min={toLocalInput(new Date())} onChange={(e) => { setAt(e.target.value); setError(null); }} aria-invalid={Boolean(error) || undefined} />
                </span>
              )}
            </span>
          </label>
        ))}
        {error && <p className="text-xs text-red-600">{error}</p>}
      </div>
    </Modal>
  );
}

