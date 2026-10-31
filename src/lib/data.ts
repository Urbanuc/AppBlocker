import "server-only";
import { cache } from "react";
import { redirect } from "next/navigation";
import { challengeProgress, todayInTz } from "@/lib/game";
import { signPaths } from "@/lib/media";
import { createClient } from "@/lib/supabase/server";
import type { ChallengeSettings, PlayerStats, Profile, RpcSummary } from "@/lib/types";

export type AppContext = Awaited<ReturnType<typeof loadContext>>;

async function loadContext() {
  const supabase = await createClient();
  const { data: claimData } = await supabase.auth.getClaims();
  const userId = claimData?.claims?.sub as string | undefined;
  if (!userId) redirect("/login");

  const { data: profile } = await supabase.from("profiles").select("*").eq("id", userId).maybeSingle<Profile>();
  if (!profile) return { kind: "not_member" as const, supabase, userId };

  // Reconcile rewards + time-based notifications + presence heartbeat.
  const { data: sync, error: syncError } = await supabase.rpc("sync_my_state");
  if (syncError) console.error("sync_my_state failed", syncError.message);

  const [{ data: settings, error: settingsError }, { data: stats, error: statsError }] = await Promise.all([
    supabase.from("challenge_settings").select("*").eq("id", 1).single<ChallengeSettings>(),
    supabase.rpc("get_player_stats"),
  ]);
  if (settingsError || !settings) throw new Error("Could not load challenge settings. Did you run the SQL migration?");
  if (statsError) throw new Error("Could not load operative statistics.");

  const players = (stats ?? []) as PlayerStats[];
  const avatars = await signPaths(supabase, players.map((p) => p.avatar_url));
  for (const p of players) p.avatar_signed = p.avatar_url ? (avatars[p.avatar_url] ?? null) : null;

  const today = todayInTz(settings.timezone);
  const progress = challengeProgress(settings, today);
  const me = players.find((p) => p.id === userId)!;
  const other = players.find((p) => p.id !== userId) ?? null;

  return {
    kind: "member" as const,
    supabase,
    userId,
    profile,
    isAdmin: profile.role === "admin",
    settings,
    progress,
    today,
    players,
    me,
    other,
    sync: (sync ?? { points_delta: 0, new_achievements: [] }) as RpcSummary,
  };
}

/** Per-request memoized context. */
export const getAppContext = cache(loadContext);

/** Context for pages inside the authenticated app (layout already handled non-members). */
export async function requireMember() {
  const ctx = await getAppContext();
  if (ctx.kind !== "member") redirect("/login");
  return ctx;
}

export async function requireAdmin() {
  const ctx = await requireMember();
  if (!ctx.isAdmin) redirect("/");
  return ctx;
}
