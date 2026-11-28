import type { ComponentType, ReactNode } from "react";
import { LayoutDashboard, MessageSquareText, PenLine, PlugZap, UsersRound } from "lucide-react";
import { cn } from "./ui";
import { useIntegrations } from "../lib/integrations";

export type Route = "overview" | "leads" | "content" | "outbox" | "integrations";

interface NavItem {
  route: Route;
  label: string;
  short: string;
  icon: ComponentType<{ className?: string }>;
}

export const NAV: NavItem[] = [
  { route: "overview", label: "Tổng quan", short: "Tổng quan", icon: LayoutDashboard },
  { route: "leads", label: "Lead", short: "Lead", icon: UsersRound },
  { route: "content", label: "Nội dung", short: "Nội dung", icon: PenLine },
  { route: "outbox", label: "Tin nhắn", short: "Tin nhắn", icon: MessageSquareText },
];

const SYSTEM_NAV: NavItem[] = [{ route: "integrations", label: "Tích hợp", short: "Tích hợp", icon: PlugZap }];

export const ROUTE_TITLES: Record<Route, string> = {
  overview: "Tổng quan",
  leads: "Lead",
  content: "Nội dung",
  outbox: "Tin nhắn gửi đi",
  integrations: "Tích hợp",
};

export function BrandMark({ className }: { className?: string }) {
  // A pulse line: clinic + live activity. Drawn with tokens so it works on the dark sidebar too.
  return (
    <span aria-hidden className={cn("grid size-8 shrink-0 place-items-center rounded-lg bg-primary text-primary-foreground", className)}>
      <svg viewBox="0 0 24 24" className="size-5" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
        <path d="M3 12.5h4l2.5-5 4 10 2.5-5H21" />
      </svg>
    </span>
  );
}

function SidebarLink({ item, active }: { item: NavItem; active: boolean }) {
  const Icon = item.icon;
  return (
    <a
      href={`#/${item.route}`}
      aria-current={active ? "page" : undefined}
      className={cn(
        "flex h-10 w-full items-center gap-2.5 rounded-xl px-3 text-sm outline-hidden transition-colors",
        active ? "bg-primary-light font-medium text-primary" : "text-foreground/70 hover:bg-item-hover hover:text-foreground",
      )}
    >
      <Icon className="size-4 shrink-0" />
      {item.label}
    </a>
  );
}

export function Shell({ route, children, headerRight }: { route: Route; children: ReactNode; headerRight?: ReactNode }) {
  const { items, isFallback } = useIntegrations();
  const simulatedCount = items.filter((item) => item.mode === "simulated").length;

  return (
    <div className="flex min-h-full">
      {/* Dark Sidebar (P13): the whole column carries force-dark so every child reads dark tokens. */}
      <aside className="force-dark sticky top-0 hidden h-dvh w-60 shrink-0 flex-col bg-surface text-foreground lg:flex">
        <div className="flex h-14 shrink-0 items-center gap-2.5 px-4">
          <BrandMark />
          <div className="min-w-0 leading-tight">
            <p className="text-sm font-semibold text-foreground">CareFlow</p>
            <p className="truncate text-xs text-muted">Lead và chăm sóc khách</p>
          </div>
        </div>
        <nav aria-label="Điều hướng chính" className="flex min-h-0 flex-1 flex-col overflow-y-auto px-3 py-3">
          <div className="flex flex-col gap-1">
            {NAV.map((item) => (
              <SidebarLink key={item.route} item={item} active={route === item.route} />
            ))}
          </div>
          <p className="mt-6 flex h-8 items-center px-3 text-xs font-medium tracking-wide text-muted uppercase">Hệ thống</p>
          <div className="flex flex-col gap-1">
            {SYSTEM_NAV.map((item) => (
              <SidebarLink key={item.route} item={item} active={route === item.route} />
            ))}
          </div>
        </nav>
        <a href="#/integrations" className="m-3 flex flex-col gap-1.5 rounded-xl border border-border px-3 py-3 text-xs text-muted outline-hidden transition-colors hover:bg-item-hover">
          <span className="flex items-center gap-2 font-medium text-foreground">
            <span aria-hidden className="size-1.5 rounded-full bg-primary" />
            Môi trường demo
          </span>
          <span className="text-pretty">
            {simulatedCount > 0 ? `${simulatedCount} tích hợp đang mô phỏng${isFallback ? " (theo cấu hình mặc định)" : ""}.` : "Mọi tích hợp đang chạy thật."} Xem chi tiết
          </span>
        </a>
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex h-14 shrink-0 items-center gap-3 border-b border-border bg-surface px-4 sm:px-6">
          <BrandMark className="size-7 lg:hidden" />
          <h1 className="min-w-0 flex-1 truncate text-base font-semibold text-foreground lg:text-lg">{ROUTE_TITLES[route]}</h1>
          {headerRight}
        </header>
        <main className="flex-1 p-4 pb-24 sm:p-6 sm:pb-24 lg:pb-6">{children}</main>
      </div>

      {/* Under lg: bottom bar, 5 main items (shell.md, "Thanh điều hướng dưới"). */}
      <nav aria-label="Điều hướng chính" className="fixed inset-x-0 bottom-0 z-30 grid grid-cols-5 border-t border-border-strong bg-surface pb-[env(safe-area-inset-bottom)] lg:hidden">
        {[...NAV, ...SYSTEM_NAV].map((item) => {
          const Icon = item.icon;
          const active = route === item.route;
          return (
            <a
              key={item.route}
              href={`#/${item.route}`}
              aria-current={active ? "page" : undefined}
              className={cn("flex h-16 min-w-0 flex-col items-center justify-center gap-1 text-xs outline-hidden", active ? "font-medium text-primary" : "text-muted")}
            >
              <Icon className="size-5" />
              <span className="max-w-full truncate px-1">{item.short}</span>
            </a>
          );
        })}
      </nav>
    </div>
  );
}

