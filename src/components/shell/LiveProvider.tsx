"use client";

import { AnimatePresence, motion } from "framer-motion";
import { Bell, Sparkles, X } from "lucide-react";
import { useRouter } from "next/navigation";
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { AchievementIcon } from "@/components/icons";
import { getBrowserClient } from "@/lib/supabase/client";
import type { AppNotification, RpcSummary, UnlockedAchievementSummary } from "@/lib/types";

interface Toast {
  id: string;
  title: string;
  message?: string;
  tone: "ok" | "danger" | "info";
}

interface LiveContextValue {
  online: Set<string>;
  connected: boolean;
  toast: (t: Omit<Toast, "id">) => void;
  celebrate: (summary: RpcSummary | null | undefined) => void;
}

const LiveContext = createContext<LiveContextValue | null>(null);

export function useLive() {
  const ctx = useContext(LiveContext);
  if (!ctx) throw new Error("useLive must be used inside <LiveProvider>");
  return ctx;
}

export const BROWSER_NOTIFY_KEY = "nnn-browser-notifications";

function browserNotify(title: string, body: string) {
  try {
    if (typeof Notification === "undefined" || Notification.permission !== "granted") return;
    if (localStorage.getItem(BROWSER_NOTIFY_KEY) !== "on") return;
    if (document.visibilityState === "visible") return; // in-app toast already shows it
    new Notification(title, { body, icon: "/icon.svg", tag: title });
  } catch {
    /* notifications unsupported */
  }
}

/**
 * Realtime hub: postgres_changes → router.refresh(), presence for online
 * status, toasts and the animated achievement unlock popup.
 */
export function LiveProvider({
  userId,
  username,
  initialUnlocks,
  profileSignatures,
  children,
}: {
  userId: string;
  username: string;
  initialUnlocks: UnlockedAchievementSummary[];
  /** id → "username|avatar_url|player_title" as currently rendered */
  profileSignatures: Record<string, string>;
  children: ReactNode;
}) {
  const router = useRouter();
  const [online, setOnline] = useState<Set<string>>(() => new Set([userId]));
  const [connected, setConnected] = useState(false);
  const [toasts, setToasts] = useState<Toast[]>([]);
  const [unlocks, setUnlocks] = useState<UnlockedAchievementSummary[]>([]);
  const seenUnlocks = useRef(new Set<string>());
  const profileSigs = useRef(profileSignatures);
  useEffect(() => {
    profileSigs.current = profileSignatures;
  }, [profileSignatures]);
  const refreshTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const refresh = useCallback(() => {
    if (refreshTimer.current) clearTimeout(refreshTimer.current);
    refreshTimer.current = setTimeout(() => router.refresh(), 350);
  }, [router]);

  const toast = useCallback((t: Omit<Toast, "id">) => {
    const id = crypto.randomUUID();
    setToasts((prev) => [...prev.slice(-3), { ...t, id }]);
    setTimeout(() => setToasts((prev) => prev.filter((x) => x.id !== id)), 5000);
  }, []);

  const queueUnlock = useCallback((a: UnlockedAchievementSummary) => {
    if (seenUnlocks.current.has(a.id)) return;
    seenUnlocks.current.add(a.id);
    setUnlocks((prev) => [...prev, a]);
  }, []);

  // unlocks that happened during server-side sync (initial load / refresh)
  useEffect(() => {
    initialUnlocks.forEach(queueUnlock);
  }, [initialUnlocks, queueUnlock]);

  const celebrate = useCallback(
    (summary: RpcSummary | null | undefined) => {
      if (!summary) return;
      if (summary.points_delta > 0) toast({ title: `+${summary.points_delta} POINTS`, message: "Credited to your ledger.", tone: "ok" });
      if (summary.points_delta < 0) toast({ title: `${summary.points_delta} POINTS`, message: "Ledger adjusted.", tone: "danger" });
      summary.new_achievements?.forEach(queueUnlock);
    },
    [toast, queueUnlock],
  );

  useEffect(() => {
    const supabase = getBrowserClient();
    let cancelled = false;
    const channels: ReturnType<typeof supabase.channel>[] = [];

    (async () => {
      const { data } = await supabase.auth.getSession();
      await supabase.realtime.setAuth(data.session?.access_token ?? null);
      if (cancelled) return;

      const db = supabase.channel(`nnn-db-${userId}`);
      // profile rows also change on every presence heartbeat (last_seen_at);
      // only refresh when something visible changed, otherwise we'd loop.
      db.on("postgres_changes", { event: "*", schema: "public", table: "profiles" }, (payload) => {
        const row = (payload.new ?? {}) as { id?: string; username?: string; avatar_url?: string | null; player_title?: string };
        if (!row.id) return refresh();
        const sig = `${row.username}|${row.avatar_url}|${row.player_title}`;
        if (payload.eventType !== "UPDATE" || profileSigs.current[row.id] !== sig) refresh();
      });
      for (const table of [
        "point_transactions",
        "daily_checkins",
        "daily_drops",
        "daily_challenges",
        "challenge_completions",
        "challenge_settings",
      ]) {
        db.on("postgres_changes", { event: "*", schema: "public", table }, refresh);
      }
      db.on("postgres_changes", { event: "*", schema: "public", table: "user_achievements" }, async (payload) => {
        refresh();
        const row = payload.new as { user_id?: string; achievement_id?: string };
        if (payload.eventType !== "INSERT" || row.user_id !== userId || !row.achievement_id) return;
        const { data: a } = await supabase
          .from("achievements")
          .select("id,name,description,icon,points_reward")
          .eq("id", row.achievement_id)
          .maybeSingle<UnlockedAchievementSummary>();
        if (a) queueUnlock(a);
      });
      db.on("postgres_changes", { event: "*", schema: "public", table: "notifications", filter: `user_id=eq.${userId}` }, (payload) => {
        refresh();
        if (payload.eventType !== "INSERT") return;
        const n = payload.new as AppNotification;
        if (n.kind !== "achievement") toast({ title: n.title, message: n.message, tone: n.kind === "lead" ? "danger" : "info" });
        browserNotify(n.title, n.message);
      });
      db.subscribe((status) => setConnected(status === "SUBSCRIBED"));
      channels.push(db);

      const presence = supabase.channel("nnn-presence", { config: { presence: { key: userId } } });
      presence.on("presence", { event: "sync" }, () => {
        setOnline(new Set([userId, ...Object.keys(presence.presenceState())]));
      });
      presence.subscribe(async (status) => {
        if (status === "SUBSCRIBED") await presence.track({ username, online_at: new Date().toISOString() });
      });
      channels.push(presence);
    })();

    // heartbeat for "last seen"
    const beat = setInterval(() => {
      if (document.visibilityState === "visible") {
        supabase.from("profiles").update({ last_seen_at: new Date().toISOString() }).eq("id", userId).then(() => undefined);
      }
    }, 120_000);
    const onVisible = () => document.visibilityState === "visible" && refresh();
    document.addEventListener("visibilitychange", onVisible);

    return () => {
      cancelled = true;
      clearInterval(beat);
      document.removeEventListener("visibilitychange", onVisible);
      channels.forEach((c) => supabase.removeChannel(c));
    };
  }, [userId, username, refresh, toast, queueUnlock]);

  const value = useMemo(() => ({ online, connected, toast, celebrate }), [online, connected, toast, celebrate]);
  const current = unlocks[0];

  return (
    <LiveContext value={value}>
      {children}

      {/* toasts */}
      <div className="pointer-events-none fixed inset-x-0 top-16 z-[60] flex flex-col items-center gap-2 px-4 lg:top-4 lg:items-end">
        <AnimatePresence initial={false}>
          {toasts.map((t) => (
            <motion.div
              key={t.id}
              layout
              initial={{ opacity: 0, y: -12, scale: 0.96 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, x: 40 }}
              className={`pointer-events-auto flex w-full max-w-sm items-start gap-3 rounded-xl border bg-panel/95 px-4 py-3 shadow-2xl backdrop-blur ${
                t.tone === "ok" ? "border-neon/40" : t.tone === "danger" ? "border-alert/40" : "border-line-strong"
              }`}
            >
              <Bell className={`mt-0.5 size-4 shrink-0 ${t.tone === "danger" ? "text-alert" : "text-neon"}`} aria-hidden />
              <div className="min-w-0 flex-1">
                <p className="font-mono text-xs font-bold uppercase tracking-wider">{t.title}</p>
                {t.message && <p className="mt-0.5 line-clamp-2 text-xs text-dim">{t.message}</p>}
              </div>
              <button
                type="button"
                onClick={() => setToasts((p) => p.filter((x) => x.id !== t.id))}
                className="text-faint hover:text-ink"
                aria-label="Dismiss"
              >
                <X className="size-4" />
              </button>
            </motion.div>
          ))}
        </AnimatePresence>
      </div>

      {/* achievement unlock */}
      <AnimatePresence>
        {current && (
          <motion.div
            key={current.id}
            className="fixed inset-0 z-[70] grid place-items-center bg-void/70 px-6 backdrop-blur-sm"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setUnlocks((p) => p.slice(1))}
          >
            <motion.div
              role="dialog"
              aria-label="Achievement unlocked"
              initial={{ scale: 0.6, rotate: -4, opacity: 0 }}
              animate={{ scale: 1, rotate: 0, opacity: 1 }}
              exit={{ scale: 0.9, opacity: 0 }}
              transition={{ type: "spring", stiffness: 260, damping: 18 }}
              className="brackets glow-neon relative w-full max-w-xs overflow-hidden rounded-3xl border border-neon/50 bg-panel p-6 text-center"
            >
              <motion.div
                className="pointer-events-none absolute inset-0"
                initial={{ opacity: 0.6 }}
                animate={{ opacity: 0 }}
                transition={{ duration: 1.2 }}
                style={{ background: "radial-gradient(circle at 50% 35%, rgb(61 255 139 / 0.35), transparent 60%)" }}
              />
              <p className="flex items-center justify-center gap-2 font-mono text-[10px] uppercase tracking-[0.3em] text-neon">
                <Sparkles className="size-3.5" aria-hidden /> Achievement unlocked
              </p>
              <motion.div
                className="mx-auto mt-5 grid size-20 place-items-center rounded-2xl border border-neon/60 bg-neon-deep text-neon"
                initial={{ rotate: -180, scale: 0 }}
                animate={{ rotate: 0, scale: 1 }}
                transition={{ delay: 0.15, type: "spring", stiffness: 200, damping: 14 }}
              >
                <AchievementIcon name={current.icon} className="size-9" />
              </motion.div>
              <h3 className="text-glow mt-5 text-xl font-bold uppercase tracking-[0.12em]">{current.name}</h3>
              <p className="mt-2 text-sm text-dim">{current.description}</p>
              {current.points_reward > 0 && (
                <p className="mt-4 font-mono text-2xl font-bold text-neon">+{current.points_reward} PTS</p>
              )}
              <p className="mt-5 font-mono text-[10px] uppercase tracking-[0.2em] text-faint">Tap to continue</p>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </LiveContext>
  );
}
