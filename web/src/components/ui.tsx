import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useId,
  useRef,
  useState,
  type ButtonHTMLAttributes,
  type ComponentType,
  type InputHTMLAttributes,
  type ReactNode,
  type TextareaHTMLAttributes,
} from "react";
import { createPortal } from "react-dom";
import { Check, ChevronDown, CircleAlert, CircleCheck, LoaderCircle, RotateCw, X } from "lucide-react";

export const cn = (...parts: Array<string | false | null | undefined>) => parts.filter(Boolean).join(" ");

type IconType = ComponentType<{ className?: string; "aria-hidden"?: boolean }>;

/* ---------- Button: four variants (I1), outline is the default ---------- */

type ButtonVariant = "outline" | "primary" | "secondary" | "ghost" | "danger";
type ButtonSize = "md" | "sm" | "form";

interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
  size?: ButtonSize;
  icon?: IconType;
  isLoading?: boolean;
}

export function Button({ variant = "outline", size = "md", icon: Icon, isLoading, className, children, onClick, type = "button", ...rest }: ButtonProps) {
  return (
    <button
      type={type}
      aria-busy={isLoading || undefined}
      aria-disabled={isLoading || undefined}
      onClick={(event) => {
        if (isLoading) {
          event.preventDefault();
          return;
        }
        onClick?.(event);
      }}
      className={cn(
        "relative inline-flex shrink-0 cursor-pointer items-center justify-center gap-2 text-sm font-medium leading-tight whitespace-nowrap transition-colors outline-hidden",
        "disabled:cursor-not-allowed disabled:not-aria-busy:opacity-50 aria-busy:cursor-progress",
        size === "md" && "min-h-10 rounded-xl px-4 py-2",
        size === "form" && "min-h-11 rounded-xl px-4 py-2 md:min-h-10",
        size === "sm" && "min-h-8 rounded-lg px-3 py-1",
        variant === "outline" && "border border-border-strong bg-surface text-foreground hover:bg-button-hover",
        variant === "primary" && "bg-primary text-primary-foreground hover:bg-primary-hover",
        variant === "secondary" && "bg-secondary text-foreground hover:bg-secondary-hover",
        variant === "ghost" && "bg-transparent text-muted hover:bg-foreground/5 hover:text-foreground",
        variant === "danger" && "bg-rose-500/10 text-rose-700 hover:bg-rose-500/15",
        className,
      )}
      {...rest}
    >
      {isLoading ? (
        <LoaderCircle className="size-4 shrink-0 animate-spin motion-reduce:animate-none" aria-hidden />
      ) : Icon ? (
        <Icon className="size-4 shrink-0" aria-hidden />
      ) : null}
      {children}
    </button>
  );
}

/* ---------- Badge (M7): light background + -700 text of the same hue ---------- */

export type Tone = "neutral" | "success" | "warning" | "error" | "primary";

export function Badge({ tone = "neutral", children, className, title, dot }: { tone?: Tone; children: ReactNode; className?: string; title?: string; dot?: boolean }) {
  return (
    <span
      title={title}
      className={cn(
        "inline-flex shrink-0 items-center gap-1.5 rounded-full px-2 py-0.5 text-xs font-medium whitespace-nowrap",
        tone === "neutral" && "bg-zinc-100 text-zinc-600",
        tone === "success" && "bg-emerald-50 text-emerald-700",
        tone === "warning" && "bg-amber-50 text-amber-700",
        tone === "error" && "bg-red-50 text-red-700",
        tone === "primary" && "bg-primary-light text-primary",
        className,
      )}
    >
      {dot && <span aria-hidden className="size-1.5 rounded-full bg-current" />}
      {children}
    </span>
  );
}

/** Calm marker for integrations that are faked on this server. */
export function SimulatedBadge({ label = "Mô phỏng", title = "Tích hợp này đang chạy giả lập: tin được ghi log, chưa gửi tới nhà cung cấp thật" }: { label?: string; title?: string }) {
  return (
    <span title={title} className="inline-flex shrink-0 items-center gap-1 rounded-full border border-dashed border-foreground/25 px-2 py-px text-xs text-muted whitespace-nowrap">
      {label}
    </span>
  );
}

/* ---------- Card ---------- */

export function Card({ children, className }: { children: ReactNode; className?: string }) {
  return <section className={cn("min-w-0 rounded-2xl border border-border bg-surface", className)}>{children}</section>;
}

export function CardHeader({ title, description, actions, className }: { title: ReactNode; description?: ReactNode; actions?: ReactNode; className?: string }) {
  return (
    <div className={cn("flex flex-wrap items-start justify-between gap-x-4 gap-y-2 px-4 pt-4 sm:px-5 sm:pt-5", className)}>
      <div className="min-w-0">
        <h2 className="text-base font-semibold text-foreground">{title}</h2>
        {description && <p className="mt-0.5 text-sm text-muted text-pretty">{description}</p>}
      </div>
      {actions && <div className="flex shrink-0 flex-wrap items-center gap-2">{actions}</div>}
    </div>
  );
}

/* ---------- Empty / error / loading ---------- */

export function EmptyLine({ children, className }: { children: ReactNode; className?: string }) {
  return <p className={cn("px-4 py-10 text-center text-sm text-muted text-pretty", className)}>{children}</p>;
}

export function ErrorState({ error, onRetry, className }: { error: Error; onRetry?: () => void; className?: string }) {
  return (
    <div role="alert" className={cn("flex flex-col items-center gap-3 px-4 py-10 text-center", className)}>
      <p className="max-w-md text-sm text-muted text-pretty">
        <span className="font-medium text-foreground">Không tải được dữ liệu.</span> {error.message}
      </p>
      {onRetry && (
        <Button size="sm" icon={RotateCw} onClick={onRetry}>
          Thử lại
        </Button>
      )}
    </div>
  );
}

export function Banner({ tone = "info", children, action }: { tone?: "info" | "warning" | "error"; children: ReactNode; action?: ReactNode }) {
  return (
    <div
      role={tone === "error" ? "alert" : "status"}
      className={cn(
        "flex flex-wrap items-center gap-x-3 gap-y-2 rounded-xl border px-4 py-3 text-sm",
        tone === "info" && "border-border-strong bg-surface text-foreground",
        tone === "warning" && "border-amber-200 bg-amber-50 text-amber-800",
        tone === "error" && "border-red-200 bg-red-50 text-red-700",
      )}
    >
      <CircleAlert className="size-4 shrink-0" aria-hidden />
      <div className="min-w-0 flex-1 text-pretty">{children}</div>
      {action}
    </div>
  );
}

export function Skeleton({ className }: { className?: string }) {
  return <span aria-hidden className={cn("block animate-pulse rounded-md bg-foreground/6 motion-reduce:animate-none", className)} />;
}

/* ---------- Tabs (boxed variant, small-controls.md) ---------- */

export interface TabItem<T extends string> {
  value: T;
  label: string;
  count?: number;
}

export function Tabs<T extends string>({ items, value, onChange, label }: { items: TabItem<T>[]; value: T; onChange: (value: T) => void; label: string }) {
  const refs = useRef<Array<HTMLButtonElement | null>>([]);
  const move = (index: number) => {
    const next = (index + items.length) % items.length;
    onChange(items[next].value);
    refs.current[next]?.focus();
  };
  return (
    <>
      <StatusSelect items={items} value={value} onChange={onChange} label={label} />
    <div className="scrollbar-clean -my-0.5 hidden min-w-0 overflow-x-auto py-0.5 sm:block">
      <div role="tablist" aria-label={label} className="flex w-max gap-1 px-px">
        {items.map((item, index) => {
          const isSelected = item.value === value;
          return (
            <button
              key={item.value}
              ref={(el) => {
                refs.current[index] = el;
              }}
              type="button"
              role="tab"
              aria-selected={isSelected}
              tabIndex={isSelected ? 0 : -1}
              onClick={() => onChange(item.value)}
              onKeyDown={(event) => {
                if (event.key === "ArrowRight") move(index + 1);
                if (event.key === "ArrowLeft") move(index - 1);
                if (event.key === "Home") move(0);
                if (event.key === "End") move(items.length - 1);
              }}
              className={cn(
                "inline-flex h-9 cursor-pointer items-center gap-1.5 rounded-lg border border-transparent px-3 text-sm font-medium whitespace-nowrap outline-hidden transition-colors",
                isSelected ? "bg-tab-selected text-foreground" : "text-foreground/70 hover:bg-foreground/5 hover:text-foreground",
              )}
            >
              {item.label}
              {item.count !== undefined && <span className="text-xs font-normal tabular-nums text-foreground/70">{item.count}</span>}
            </button>
          );
        })}
      </div>
    </div>
    </>
  );
}

/** Under sm the status tabs become one select-style button: "Trạng thái: Tất cả · 32" (locked rule 7). */
function StatusSelect<T extends string>({ items, value, onChange, label }: { items: TabItem<T>[]; value: T; onChange: (value: T) => void; label: string }) {
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  const listId = useId();
  const current = items.find((item) => item.value === value) ?? items[0];
  useEffect(() => {
    if (!open) return;
    const onDown = (event: MouseEvent) => {
      if (!ref.current?.contains(event.target as Node)) setOpen(false);
    };
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") setOpen(false);
    };
    document.addEventListener("mousedown", onDown);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onDown);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);
  return (
    <div ref={ref} className="relative sm:hidden">
      <button
        type="button"
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-controls={listId}
        aria-label={label}
        onClick={() => setOpen((v) => !v)}
        className="flex h-11 w-full cursor-pointer items-center gap-1.5 rounded-xl border border-border-strong bg-surface px-3 text-sm outline-hidden aria-expanded:border-focus aria-expanded:ring-2 aria-expanded:ring-focus"
      >
        <span className="text-muted">Trạng thái:</span>
        <span className="min-w-0 truncate font-medium text-foreground">{current.label}</span>
        {current.count !== undefined && <span className="tabular-nums text-muted">· {current.count}</span>}
        <ChevronDown className={cn("ml-auto size-4 shrink-0 text-muted transition-transform duration-200", open && "rotate-180")} aria-hidden />
      </button>
      <ul
        id={listId}
        role="listbox"
        className={cn(
          "absolute inset-x-0 top-full z-20 mt-1 flex flex-col gap-1 rounded-xl border border-border bg-surface-overlay p-1 shadow-popover transition-[opacity,translate,visibility] duration-150 ease-out",
          open ? "visible translate-y-0 opacity-100" : "pointer-events-none invisible -translate-y-1 opacity-0",
        )}
      >
        {items.map((item) => {
          const selected = item.value === value;
          return (
            <li key={item.value} role="option" aria-selected={selected} className="shrink-0">
              <button
                type="button"
                tabIndex={open ? 0 : -1}
                onClick={() => {
                  onChange(item.value);
                  setOpen(false);
                }}
                className="flex h-11 w-full shrink-0 cursor-pointer items-center gap-2 rounded-lg px-3 text-left text-sm text-foreground outline-hidden hover:bg-item-hover"
              >
                <span className="min-w-0 flex-1 truncate">{item.label}</span>
                {item.count !== undefined && <span className="tabular-nums text-muted">{item.count}</span>}
                <Check className={cn("size-4 shrink-0 text-primary", !selected && "invisible")} aria-hidden />
              </button>
            </li>
          );
        })}
      </ul>
    </div>
  );
}

/* ---------- Form fields ---------- */

const fieldBase =
  "w-full min-w-0 rounded-xl border border-border-strong bg-surface px-3 text-base text-foreground placeholder:text-muted outline-hidden transition-[border-color,box-shadow] focus:border-focus focus:ring-2 focus:ring-focus md:text-sm aria-invalid:border-red-500 aria-invalid:ring-2 aria-invalid:ring-red-500/10";

export function Field({ label, hint, error, children, required, htmlFor }: { label: string; hint?: ReactNode; error?: string | null; children: ReactNode; required?: boolean; htmlFor: string }) {
  return (
    <div className="flex min-w-0 flex-col gap-1.5">
      <label htmlFor={htmlFor} className="text-sm font-medium text-foreground">
        {label}
        {required && <span className="ml-0.5 text-red-600" aria-hidden>*</span>}
      </label>
      {children}
      {error ? <p className="text-xs text-red-600">{error}</p> : hint ? <p className="text-xs text-muted text-pretty">{hint}</p> : null}
    </div>
  );
}

export function TextInput({ className, ...rest }: InputHTMLAttributes<HTMLInputElement>) {
  return <input className={cn(fieldBase, "h-11 md:h-10", className)} {...rest} />;
}

export function TextArea({ className, ...rest }: TextareaHTMLAttributes<HTMLTextAreaElement>) {
  return <textarea className={cn(fieldBase, "min-h-24 resize-y py-2.5 leading-relaxed", className)} {...rest} />;
}

/* ---------- Overlays: modal + right panel with enter/exit motion (overlay.md) ---------- */

function useMounted(open: boolean, exitMs: number) {
  const [mounted, setMounted] = useState(open);
  const [shown, setShown] = useState(false);
  useEffect(() => {
    if (open) {
      setMounted(true);
      const raf = requestAnimationFrame(() => requestAnimationFrame(() => setShown(true)));
      return () => cancelAnimationFrame(raf);
    }
    setShown(false);
    const timer = window.setTimeout(() => setMounted(false), exitMs);
    return () => window.clearTimeout(timer);
  }, [open, exitMs]);
  return { mounted, shown };
}

function useEscape(open: boolean, onClose: () => void) {
  useEffect(() => {
    if (!open) return;
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") onClose();
    };
    document.addEventListener("keydown", onKey);
    const previous = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      document.removeEventListener("keydown", onKey);
      document.body.style.overflow = previous;
    };
  }, [open, onClose]);
}

export function Modal({ open, onClose, title, description, children, footer }: { open: boolean; onClose: () => void; title: string; description?: ReactNode; children: ReactNode; footer?: ReactNode }) {
  const { mounted, shown } = useMounted(open, 200);
  const titleId = useId();
  useEscape(open, onClose);
  if (!mounted) return null;
  return createPortal(
    <div className="fixed inset-0 z-50 flex items-end justify-center p-0 sm:items-center sm:p-4">
      <div aria-hidden onClick={onClose} className={cn("absolute inset-0 bg-black/30 transition-opacity duration-200", shown ? "opacity-100" : "opacity-0")} />
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        className={cn(
          "relative flex max-h-[90dvh] w-full flex-col rounded-t-2xl border border-border bg-surface shadow-modal transition-[opacity,scale,translate] duration-200 ease-out motion-reduce:transition-opacity sm:max-w-md sm:rounded-2xl",
          shown ? "translate-y-0 opacity-100 sm:scale-100" : "translate-y-4 opacity-0 sm:translate-y-0 sm:scale-[0.97]",
        )}
      >
        <div className="flex items-start gap-3 px-5 pt-5 pb-3 sm:px-6">
          <div className="min-w-0 flex-1">
            <h2 id={titleId} className="text-base font-semibold text-foreground">{title}</h2>
            {description && <p className="mt-1 text-sm text-muted text-pretty">{description}</p>}
          </div>
          <button type="button" aria-label="Đóng" onClick={onClose} className="-mr-2 grid size-9 shrink-0 cursor-pointer place-items-center rounded-lg text-foreground/60 outline-hidden transition-colors hover:bg-foreground/5 hover:text-foreground">
            <X className="size-5" aria-hidden />
          </button>
        </div>
        <div className="min-h-0 flex-1 overflow-y-auto px-5 pb-2 sm:px-6">{children}</div>
        {footer && <div className="flex flex-wrap justify-end gap-2 px-5 pt-3 pb-5 sm:px-6">{footer}</div>}
      </div>
    </div>,
    document.body,
  );
}

export function Panel({ open, onClose, title, description, children, footer }: { open: boolean; onClose: () => void; title: string; description?: ReactNode; children: ReactNode; footer?: ReactNode }) {
  const { mounted, shown } = useMounted(open, 350);
  const titleId = useId();
  useEscape(open, onClose);
  if (!mounted) return null;
  const ease = "ease-[cubic-bezier(0.32,0.72,0,1)]";
  return createPortal(
    <div className="fixed inset-0 z-50">
      <div aria-hidden onClick={onClose} className={cn("absolute inset-0 bg-black/15 transition-opacity", ease, shown ? "opacity-100 duration-500" : "opacity-0 duration-[350ms]")} />
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        className={cn(
          "absolute inset-y-0 right-0 flex w-full flex-col bg-surface shadow-modal transition-transform motion-reduce:transition-none sm:w-[28rem]",
          ease,
          shown ? "translate-x-0 duration-500" : "translate-x-full duration-[350ms]",
        )}
      >
        <div className="flex items-start gap-3 border-b border-border px-5 pt-5 pb-4 sm:px-6">
          <div className="min-w-0 flex-1">
            <h2 id={titleId} className="text-lg font-semibold text-foreground">{title}</h2>
            {description && <p className="mt-1 text-sm text-muted text-pretty">{description}</p>}
          </div>
          <button type="button" aria-label="Đóng" onClick={onClose} className="-mr-2 grid size-9 shrink-0 cursor-pointer place-items-center rounded-lg text-foreground/60 outline-hidden transition-colors hover:bg-foreground/5 hover:text-foreground">
            <X className="size-5" aria-hidden />
          </button>
        </div>
        <div className="min-h-0 flex-1 overflow-y-auto px-5 py-6 sm:px-6">{children}</div>
        {footer && <div className="flex flex-wrap justify-end gap-2 border-t border-border px-5 py-4 sm:px-6">{footer}</div>}
      </div>
    </div>,
    document.body,
  );
}

/* ---------- Toasts (overlay.md, Toast) ---------- */

interface ToastItem {
  id: number;
  tone: "success" | "error";
  title: string;
  description?: string;
  leaving?: boolean;
}

const ToastContext = createContext<(toast: Omit<ToastItem, "id">) => void>(() => {});

export const useToast = () => useContext(ToastContext);

export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<ToastItem[]>([]);
  const nextId = useRef(1);

  const dismiss = useCallback((id: number) => {
    setToasts((list) => list.map((t) => (t.id === id ? { ...t, leaving: true } : t)));
    window.setTimeout(() => setToasts((list) => list.filter((t) => t.id !== id)), 220);
  }, []);

  const push = useCallback(
    (toast: Omit<ToastItem, "id">) => {
      const id = nextId.current++;
      setToasts((list) => [...list.slice(-2), { ...toast, id }]);
      if (toast.tone === "success") window.setTimeout(() => dismiss(id), 4000);
    },
    [dismiss],
  );

  return (
    <ToastContext.Provider value={push}>
      {children}
      <section aria-live="polite" aria-label="Thông báo" className="pointer-events-none fixed inset-x-0 top-3 z-[60] flex flex-col items-center gap-2 px-4 sm:inset-x-auto sm:top-auto sm:right-4 sm:bottom-4 sm:items-end sm:px-0">
        {toasts.map((toast) => (
          <ToastView key={toast.id} toast={toast} onClose={() => dismiss(toast.id)} />
        ))}
      </section>
    </ToastContext.Provider>
  );
}

function ToastView({ toast, onClose }: { toast: ToastItem; onClose: () => void }) {
  const [entered, setEntered] = useState(false);
  useEffect(() => {
    const raf = requestAnimationFrame(() => setEntered(true));
    return () => cancelAnimationFrame(raf);
  }, []);
  const visible = entered && !toast.leaving;
  return (
    <div
      role={toast.tone === "error" ? "alert" : "status"}
      className={cn(
        "pointer-events-auto flex w-full max-w-md min-w-0 items-center gap-3 rounded-2xl border border-border bg-surface-overlay py-3 pr-3 pl-4 shadow-popover transition-[opacity,scale,translate] duration-200 ease-out motion-reduce:transition-opacity sm:w-auto sm:min-w-72",
        visible ? "translate-y-0 opacity-100" : "-translate-y-full opacity-0 sm:translate-y-full",
      )}
    >
      {toast.tone === "success" ? <CircleCheck className="size-5 shrink-0 text-emerald-600" aria-hidden /> : <CircleAlert className="size-5 shrink-0 text-red-600" aria-hidden />}
      <div className="min-w-0 flex-1">
        <p className={cn("text-sm text-pretty text-foreground", toast.description && "font-medium")}>{toast.title}</p>
        {toast.description && <p className="text-sm text-muted text-pretty">{toast.description}</p>}
      </div>
      {toast.tone === "error" && (
        <button type="button" aria-label="Đóng" onClick={onClose} className="grid size-8 shrink-0 cursor-pointer place-items-center rounded-lg text-muted outline-hidden hover:bg-item-hover hover:text-foreground">
          <X className="size-4" aria-hidden />
        </button>
      )}
    </div>
  );
}
