import "server-only";
import { addDays, diffDays, todayInTz } from "@/lib/game";
import type { ServerSupabase } from "@/lib/supabase/server";
import type { ChallengeSettings, CheckinResponse, DailyCheckin, PlayerStats, PointTransaction } from "@/lib/types";

/** Everything the statistics + archive pages chart. */
export async function loadSeries(supabase: ServerSupabase, settings: ChallengeSettings, players: PlayerStats[], today: string) {
  const [{ data: checkins }, { data: tx }] = await Promise.all([
    supabase.from("daily_checkins").select("user_id,challenge_date,response,created_at").order("challenge_date"),
    supabase.from("point_transactions").select("user_id,amount,created_at,source").order("created_at"),
  ]);

  const totalDays = diffDays(settings.start_date, settings.end_date) + 1;
  const allDays = Array.from({ length: totalDays }, (_, i) => addDays(settings.start_date, i));
  const lastPlayed = today < settings.start_date ? null : today > settings.end_date ? settings.end_date : today;
  const playedDays = lastPlayed ? allDays.filter((d) => d <= lastPlayed) : [];

  const cells: Record<string, CheckinResponse> = {};
  const rows = (checkins ?? []) as Pick<DailyCheckin, "user_id" | "challenge_date" | "response" | "created_at">[];
  for (const c of rows) cells[`${c.user_id}:${c.challenge_date}`] = c.response;

  // cumulative points by local day
  const series: Record<string, number[]> = {};
  const txs = (tx ?? []) as Pick<PointTransaction, "user_id" | "amount" | "created_at" | "source">[];
  for (const p of players) {
    const perDay = new Map<string, number>();
    for (const t of txs.filter((t) => t.user_id === p.id)) {
      let d = todayInTz(settings.timezone, new Date(t.created_at));
      if (d < settings.start_date) d = settings.start_date;
      if (d > settings.end_date) d = settings.end_date;
      perDay.set(d, (perDay.get(d) ?? 0) + t.amount);
    }
    let run = 0;
    series[p.id] = playedDays.map((d) => (run += perDay.get(d) ?? 0));
  }

  const hour = (iso: string) =>
    Number(new Intl.DateTimeFormat("en-GB", { timeZone: settings.timezone, hour: "2-digit", hourCycle: "h23" }).format(new Date(iso)));
  const { night_owl_start_hour: ns, night_owl_end_hour: ne } = settings;
  const isLate = (h: number) => (ns > ne ? h >= ns || h < ne : h >= ns && h < ne);
  const perPlayer = Object.fromEntries(
    players.map((p) => {
      const mine = rows.filter((r) => r.user_id === p.id);
      const pts = txs.filter((t) => t.user_id === p.id);
      return [
        p.id,
        {
          early: mine.filter((r) => hour(r.created_at) < settings.early_bird_hour).length,
          late: mine.filter((r) => isLate(hour(r.created_at))).length,
          standing: mine.filter((r) => r.response === "standing").length,
          bonus: pts.filter((t) => t.source === "bonus").reduce((s, t) => s + t.amount, 0),
          bestDay: Math.max(0, ...series[p.id].map((v, i, arr) => v - (i > 0 ? arr[i - 1] : 0))),
        },
      ];
    }),
  );

  return { allDays, playedDays, cells, series, perPlayer, totalCheckins: rows.length };
}
