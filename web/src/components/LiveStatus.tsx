import { createContext, useContext, useEffect, useState, type ReactNode } from "react";
import { cn } from "./ui";

interface Status {
  updatedAt: number | null;
  error: Error | null;
}

const SetContext = createContext<(status: Status) => void>(() => {});
const ValueContext = createContext<Status>({ updatedAt: null, error: null });

export function LiveStatusProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<Status>({ updatedAt: null, error: null });
  return (
    <SetContext.Provider value={setStatus}>
      <ValueContext.Provider value={status}>{children}</ValueContext.Provider>
    </SetContext.Provider>
  );
}

/** A screen reports the freshness of its main poll; the header shows it. */
export function useReportStatus(updatedAt: number | null, error: Error | null) {
  const set = useContext(SetContext);
  useEffect(() => {
    set({ updatedAt, error });
  }, [set, updatedAt, error]);
  useEffect(() => () => set({ updatedAt: null, error: null }), [set]);
}

export function LiveStatus() {
  const { updatedAt, error } = useContext(ValueContext);
  const [now, setNow] = useState(Date.now());
  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, []);

  if (!updatedAt && !error) return null;
  const seconds = updatedAt ? Math.max(0, Math.round((now - updatedAt) / 1000)) : null;
  const isStale = Boolean(error) && updatedAt !== null;
  const label = error
    ? updatedAt
      ? `Mất kết nối, đang thử lại`
      : "Chưa kết nối được"
    : seconds !== null && seconds < 3
      ? "Vừa cập nhật"
      : `Cập nhật ${seconds} giây trước`;

  return (
    <p
      className={cn("flex shrink-0 items-center gap-2 text-xs whitespace-nowrap", error ? "text-amber-700" : "text-muted")}
      title={error ? error.message : "Tự làm mới mỗi 5 giây"}
      aria-live="off"
    >
      <span
        aria-hidden
        className={cn("size-2 rounded-full", error ? "bg-amber-500" : "bg-emerald-500")}
        style={!error && seconds !== null && seconds < 3 ? { animation: "cf-pulse 1.2s ease-in-out 1" } : undefined}
      />
      <span className={cn(isStale ? "" : "hidden sm:inline")}>{label}</span>
    </p>
  );
}
