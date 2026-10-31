"use client";

import { Bell, Radio } from "lucide-react";
import Link from "next/link";
import { Logo } from "@/components/shell/Logo";
import { useLive } from "@/components/shell/LiveProvider";
import type { NavPlayer } from "@/components/shell/Nav";
import { Avatar, StatusDot } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";

export function Header({
  me,
  players,
  dayLabel,
  dateLabel,
  unread,
}: {
  me: NavPlayer;
  players: NavPlayer[];
  dayLabel: string;
  dateLabel: string;
  unread: number;
}) {
  const { online, connected } = useLive();
  return (
    <header className="sticky top-0 z-30 border-b border-line bg-void/85 pt-[env(safe-area-inset-top)] backdrop-blur-md">
      <div className="mx-auto flex h-14 max-w-6xl items-center gap-3 px-4 sm:px-6">
        <Link href="/" className="lg:hidden" aria-label="NNN CONTROL home">
          <Logo compact />
        </Link>

        <div className="hidden items-center gap-3 lg:flex">
          <span className="rounded-md border border-neon/30 bg-neon/10 px-2 py-1 font-mono text-xs font-bold tracking-[0.15em] text-neon">{dayLabel}</span>
          <span className="font-mono text-xs tracking-[0.15em] text-dim">{dateLabel}</span>
        </div>

        <div className="ml-auto flex items-center gap-2 sm:gap-3">
          <span className="font-mono text-[11px] font-bold tracking-[0.12em] text-neon lg:hidden">{dayLabel}</span>
          <span className="flex items-center gap-1.5 sm:hidden" aria-label="Operatives online">
            {players.map((p) => (
              <StatusDot key={p.id} tone={online.has(p.id) ? "ok" : "muted"} pulse={online.has(p.id)} />
            ))}
          </span>

          {/* operatives online */}
          <div className="hidden items-center gap-3 rounded-xl border border-line bg-panel/70 px-3 py-1.5 sm:flex" aria-label="Operative status">
            {players.map((p) => {
              const on = online.has(p.id);
              return (
                <span key={p.id} className="flex items-center gap-1.5 font-mono text-[11px] uppercase tracking-wider" title={on ? "Online" : "Offline"}>
                  <StatusDot tone={on ? "ok" : "muted"} pulse={on} />
                  <span className={cn(on ? "text-ink" : "text-faint", p.id === me.id && "text-neon")}>{p.username}</span>
                </span>
              );
            })}
            <span className="h-4 w-px bg-line" aria-hidden />
            <Radio className={cn("size-3.5", connected ? "text-neon" : "text-faint")} aria-label={connected ? "Live link active" : "Connecting"} />
          </div>

          <Link
            href="/notifications"
            className="relative grid size-10 place-items-center rounded-xl border border-line bg-panel/70 text-dim transition hover:border-neon/40 hover:text-neon"
            aria-label={`Notifications${unread ? ` (${unread} unread)` : ""}`}
          >
            <Bell className="size-4" />
            {unread > 0 && (
              <span className="absolute -right-1 -top-1 grid min-w-5 place-items-center rounded-md bg-alert px-1 font-mono text-[10px] font-bold text-white">
                {unread > 99 ? "99+" : unread}
              </span>
            )}
          </Link>
          <Link href="/profile" className="flex items-center gap-2" aria-label="Your profile">
            <Avatar name={me.username} src={me.avatar} size="sm" me />
            <span className="hidden text-sm font-medium xl:block">{me.username}</span>
          </Link>
        </div>
      </div>
    </header>
  );
}
