"use client";

import { LogOut, ShieldCheck } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { motion } from "framer-motion";
import { logout } from "@/app/actions/auth";
import { PRIMARY_LINKS as PRIMARY, SECONDARY_LINKS as SECONDARY } from "@/components/shell/links";
import { Logo } from "@/components/shell/Logo";
import { useLive } from "@/components/shell/LiveProvider";
import { Avatar, StatusDot } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";
import { relativeTime } from "@/lib/game";

export interface NavPlayer {
  id: string;
  username: string;
  avatar: string | null;
  lastSeen: string | null;
}

function isActive(path: string, href: string) {
  return href === "/" ? path === "/" : path === href || path.startsWith(href + "/");
}

export function Sidebar({ isAdmin, players, unread }: { isAdmin: boolean; players: NavPlayer[]; unread: number }) {
  const path = usePathname();
  const { online } = useLive();
  const items = [...PRIMARY, ...SECONDARY, ...(isAdmin ? [{ href: "/admin", label: "Command", icon: ShieldCheck }] : [])];

  return (
    <aside className="fixed inset-y-0 left-0 z-40 hidden w-64 flex-col border-r border-line bg-base/95 backdrop-blur lg:flex">
      <div className="px-5 pb-6 pt-6">
        <Link href="/" aria-label="NNN CONTROL home">
          <Logo />
        </Link>
      </div>
      <nav className="flex-1 space-y-0.5 overflow-y-auto px-3" aria-label="Main">
        {items.map((item, i) => {
          const active = isActive(path, item.href);
          return (
            <div key={item.href}>
              {i === PRIMARY.length && <p className="px-3 pb-2 pt-5 font-mono text-[9px] uppercase tracking-[0.3em] text-faint">Intel</p>}
              <Link
                href={item.href}
                className={cn(
                  "group relative flex h-10 items-center gap-3 rounded-xl px-3 text-sm font-medium transition",
                  active ? "text-neon" : "text-dim hover:bg-panel-2 hover:text-ink",
                )}
              >
                {active && (
                  <motion.span
                    layoutId="sidebar-active"
                    className="absolute inset-0 rounded-xl border border-neon/30 bg-neon/[0.07]"
                    transition={{ type: "spring", stiffness: 400, damping: 34 }}
                  />
                )}
                <item.icon className="relative size-4" aria-hidden />
                <span className="relative uppercase tracking-[0.1em]">{item.label}</span>
                {item.href === "/notifications" && unread > 0 && (
                  <span className="relative ml-auto rounded-md bg-alert px-1.5 font-mono text-[10px] font-bold text-white">{unread}</span>
                )}
              </Link>
            </div>
          );
        })}
      </nav>
      <div className="space-y-3 border-t border-line p-4">
        <p className="font-mono text-[9px] uppercase tracking-[0.3em] text-faint">Operatives</p>
        {players.map((p) => {
          const on = online.has(p.id);
          return (
            <div key={p.id} className="flex items-center gap-3">
              <Avatar name={p.username} src={p.avatar} size="sm" />
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-medium">{p.username}</p>
                <p className="flex items-center gap-1.5 font-mono text-[10px] uppercase text-faint">
                  <StatusDot tone={on ? "ok" : "muted"} pulse={on} />
                  {on ? "Online" : `Seen ${relativeTime(p.lastSeen)}`}
                </p>
              </div>
            </div>
          );
        })}
        <form action={logout}>
          <button type="submit" className="mt-1 flex w-full items-center gap-2 rounded-lg px-2 py-2 text-xs uppercase tracking-[0.15em] text-faint transition hover:bg-panel-2 hover:text-alert">
            <LogOut className="size-4" aria-hidden /> Log out
          </button>
        </form>
      </div>
    </aside>
  );
}

export function BottomNav() {
  const path = usePathname();
  return (
    <nav
      aria-label="Main"
      className="fixed inset-x-0 bottom-0 z-40 border-t border-line bg-base/95 pb-[env(safe-area-inset-bottom)] backdrop-blur lg:hidden"
    >
      <ul className="mx-auto grid max-w-lg grid-cols-5">
        {PRIMARY.map((item) => {
          const active = isActive(path, item.href);
          return (
            <li key={item.href}>
              <Link
                href={item.href}
                className={cn("relative flex h-16 flex-col items-center justify-center gap-1 transition", active ? "text-neon" : "text-faint")}
              >
                {active && (
                  <motion.span layoutId="bottom-active" className="absolute inset-x-4 top-0 h-0.5 rounded-full bg-neon shadow-[0_0_10px_rgb(61_255_139)]" />
                )}
                <item.icon className="size-5" aria-hidden />
                <span className="text-[10px] font-medium uppercase tracking-[0.06em]">{item.short ?? item.label}</span>
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}

