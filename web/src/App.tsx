import { useEffect, useState } from "react";
import { Shell, type Route } from "./components/Shell";
import { LiveStatus, LiveStatusProvider } from "./components/LiveStatus";
import { ToastProvider } from "./components/ui";
import { IntegrationsProvider } from "./lib/integrations";
import { Overview } from "./pages/Overview";
import { Leads } from "./pages/Leads";
import { Content } from "./pages/Content";
import { Outbox } from "./pages/Outbox";
import { Integrations } from "./pages/Integrations";

const ROUTES: Route[] = ["overview", "leads", "content", "outbox", "integrations"];

// Hash routing: Spring only has to serve index.html at /, no SPA fallback needed.
function readRoute(): Route {
  const name = window.location.hash.replace(/^#\/?/, "").split(/[?/]/)[0];
  return (ROUTES as string[]).includes(name) ? (name as Route) : "overview";
}

const TITLES: Record<Route, string> = {
  overview: "Tổng quan",
  leads: "Lead",
  content: "Nội dung",
  outbox: "Tin nhắn",
  integrations: "Tích hợp",
};

export function App() {
  const [route, setRoute] = useState<Route>(readRoute);
  useEffect(() => {
    const onHash = () => {
      setRoute(readRoute());
      window.scrollTo(0, 0);
    };
    window.addEventListener("hashchange", onHash);
    return () => window.removeEventListener("hashchange", onHash);
  }, []);
  useEffect(() => {
    document.title = `${TITLES[route]} · CareFlow`;
  }, [route]);

  return (
    <ToastProvider>
      <IntegrationsProvider>
        <LiveStatusProvider>
          <Shell route={route} headerRight={<LiveStatus />}>
            {route === "overview" && <Overview />}
            {route === "leads" && <Leads />}
            {route === "content" && <Content />}
            {route === "outbox" && <Outbox />}
            {route === "integrations" && <Integrations />}
          </Shell>
        </LiveStatusProvider>
      </IntegrationsProvider>
    </ToastProvider>
  );
}
