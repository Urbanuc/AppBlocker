"use client";

import { AnimatePresence, motion } from "framer-motion";
import { Award, Bell, BellOff, BellRing, CheckCheck, Gift, Hourglass, ListChecks, Package, Siren, Star, Trash2 } from "lucide-react";
import Link from "next/link";
import { useEffect, useState, useTransition } from "react";
import { clearReadNotifications, markAllNotificationsRead, markNotificationRead } from "@/app/actions/game";
import { BROWSER_NOTIFY_KEY, useLive } from "@/components/shell/LiveProvider";
import { Button, Card, CardHeader, EmptyState } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";
import { relativeTime } from "@/lib/game";
import type { AppNotification } from "@/lib/types";

const ICONS: Record<AppNotification["kind"], typeof Bell> = {
  drop: Package,
  points: Star,
  achievement: Award,
  lead: Siren,
  countdown: Hourglass,
  challenge: ListChecks,
  bonus: Gift,
  council: Bell,
  info: Bell,
};

export function NotificationList({ items }: { items: AppNotification[] }) {
  const [pending, start] = useTransition();
  const { toast } = useLive();
  const unread = items.filter((n) => !n.is_read).length;

  const run = (fn: () => Promise<{ ok: boolean; message: string }>) =>
    start(async () => {
      const res = await fn();
      if (!res.ok) toast({ title: "Error", message: res.message, tone: "danger" });
    });

  return (
    <Card>
      <CardHeader
        icon={Bell}
        kicker={`${unread} unread`}
        title="Notification history"
        action={
          <div className="flex gap-1">
            <Button size="sm" variant="ghost" disabled={pending || unread === 0} onClick={() => run(markAllNotificationsRead)} aria-label="Mark all read">
              <CheckCheck className="size-3.5" aria-hidden /> <span className="hidden sm:inline">Mark all read</span>
            </Button>
            <Button size="sm" variant="ghost" disabled={pending || items.every((n) => !n.is_read)} onClick={() => run(clearReadNotifications)} aria-label="Clear read notifications">
              <Trash2 className="size-3.5" aria-hidden />
            </Button>
          </div>
        }
      />
      {items.length === 0 ? (
        <EmptyState icon={BellOff} title="No transmissions">
          Notifications about drops, points, achievements and lead changes appear here.
        </EmptyState>
      ) : (
        <ul className="divide-y divide-line">
          <AnimatePresence initial={false}>
            {items.map((n) => {
              const Icon = ICONS[n.kind] ?? Bell;
              const body = (
                <>
                  <span
                    className={cn(
                      "grid size-9 shrink-0 place-items-center rounded-xl border",
                      n.kind === "lead" ? "border-alert/40 text-alert" : n.is_read ? "border-line-strong text-faint" : "border-neon/40 text-neon",
                    )}
                  >
                    <Icon className="size-4" aria-hidden />
                  </span>
                  <span className="min-w-0 flex-1">
                    <span className={cn("block font-mono text-xs font-bold uppercase tracking-wider", n.is_read ? "text-dim" : "text-ink")}>{n.title}</span>
                    {n.message && <span className="mt-0.5 block text-sm text-dim">{n.message}</span>}
                    <span className="mt-1 block font-mono text-[10px] uppercase text-faint">{relativeTime(n.created_at)}</span>
                  </span>
                </>
              );
              return (
                <motion.li key={n.id} layout initial={{ opacity: 0, x: -10 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0 }} className={cn("flex items-start gap-3 px-4 py-3 sm:px-5", !n.is_read && "bg-neon/[0.03]")}>
                  {n.link ? (
                    <Link href={n.link} onClick={() => !n.is_read && run(() => markNotificationRead(n.id))} className="flex min-w-0 flex-1 items-start gap-3">
                      {body}
                    </Link>
                  ) : (
                    <div className="flex min-w-0 flex-1 items-start gap-3">{body}</div>
                  )}
                  {!n.is_read && (
                    <button
                      type="button"
                      onClick={() => run(() => markNotificationRead(n.id))}
                      disabled={pending}
                      className="mt-1 shrink-0 rounded-md px-2 py-1 font-mono text-[10px] uppercase tracking-wider text-neon hover:bg-neon/10"
                    >
                      Mark read
                    </button>
                  )}
                </motion.li>
              );
            })}
          </AnimatePresence>
        </ul>
      )}
    </Card>
  );
}

/** Opt-in browser notifications. Nothing is shown without explicit permission. */
export function BrowserNotificationToggle() {
  const [state, setState] = useState<"unsupported" | "denied" | "off" | "on" | "loading">("loading");

  useEffect(() => {
    const read = () => {
      if (typeof Notification === "undefined") return "unsupported" as const;
      if (Notification.permission === "denied") return "denied" as const;
      try {
        return Notification.permission === "granted" && localStorage.getItem(BROWSER_NOTIFY_KEY) === "on" ? ("on" as const) : ("off" as const);
      } catch {
        return "off" as const;
      }
    };
    const t = setTimeout(() => setState(read()), 0);
    return () => clearTimeout(t);
  }, []);

  const enable = async () => {
    const perm = await Notification.requestPermission();
    if (perm === "granted") {
      try {
        localStorage.setItem(BROWSER_NOTIFY_KEY, "on");
      } catch {
        /* storage unavailable */
      }
      new Notification("NNN CONTROL", { body: "Browser alerts armed. The Council will reach you.", icon: "/icon.svg" });
      setState("on");
    } else setState(perm === "denied" ? "denied" : "off");
  };
  const disable = () => {
    try {
      localStorage.setItem(BROWSER_NOTIFY_KEY, "off");
    } catch {
      /* storage unavailable */
    }
    setState("off");
  };

  return (
    <Card className="flex flex-wrap items-center gap-4 p-4 sm:p-5">
      <span className="grid size-10 place-items-center rounded-xl border border-line-strong bg-panel-2 text-neon">
        <BellRing className="size-5" aria-hidden />
      </span>
      <div className="min-w-0 flex-1">
        <p className="font-semibold uppercase tracking-[0.08em]">Browser alerts</p>
        <p className="text-sm text-dim">
          {state === "unsupported"
            ? "This browser does not support notifications."
            : state === "denied"
              ? "Blocked in browser settings. Allow notifications for this site to enable."
              : "Get a system notification when something happens while NNN CONTROL is open in the background. Requires your permission."}
        </p>
      </div>
      {state === "on" ? (
        <Button variant="outline" size="sm" onClick={disable}>
          Disable
        </Button>
      ) : (
        <Button variant="primary" size="sm" onClick={enable} disabled={state !== "off"}>
          Enable
        </Button>
      )}
    </Card>
  );
}
