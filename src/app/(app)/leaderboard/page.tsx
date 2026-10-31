import { Receipt, Scale, Trophy } from "lucide-react";
import type { Metadata } from "next";
import { Leaderboard } from "@/components/leaderboard/Leaderboard";
import { Card, CardHeader, EmptyState, PageTitle } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";
import { requireMember } from "@/lib/data";
import { buildLeaderboard, formatDateTime } from "@/lib/game";
import type { PlayerStats, PointTransaction } from "@/lib/types";

export const metadata: Metadata = { title: "Leaderboard" };

const SOURCE_LABEL: Record<PointTransaction["source"], string> = {
  checkin: "Check-in",
  streak: "Streak",
  full_challenge: "Finale",
  achievement: "Badge",
  daily_challenge: "Quest",
  bonus: "Command",
};

export default async function LeaderboardPage() {
  const ctx = await requireMember();
  const { supabase, players, settings } = ctx;
  const board = buildLeaderboard(players);
  const { data: tx } = await supabase.from("point_transactions").select("*").order("created_at", { ascending: false }).limit(50);
  const ledger = (tx ?? []) as PointTransaction[];
  const nameOf = (id: string) => players.find((p) => p.id === id)?.username ?? "?";

  const metrics: { label: string; key: keyof PlayerStats }[] = [
    { label: "Points", key: "total_points" },
    { label: "Current streak", key: "current_streak" },
    { label: "Best streak", key: "max_streak" },
    { label: "Successful days", key: "successful_checkins" },
    { label: "Achievements", key: "achievements_count" },
    { label: "Challenges", key: "challenges_completed" },
  ];
  const [a, b] = players;

  return (
    <div className="space-y-5">
      <PageTitle kicker="Updated live" title="Leaderboard" />
      <Card className="overflow-hidden">
        <CardHeader icon={Trophy} kicker="Ranked by points · streak · badges" title="Standings" />
        <Leaderboard entries={board} meId={ctx.userId} />
      </Card>

      <div className="grid gap-5 lg:grid-cols-2">
        <Card>
          <CardHeader icon={Scale} kicker="Head to head" title="Comparison" />
          {a && b ? (
            <div className="space-y-4 p-4 sm:p-5">
              <div className="flex justify-between font-mono text-xs uppercase tracking-[0.15em]">
                <span className={a.id === ctx.userId ? "text-neon" : "text-ink"}>{a.username}</span>
                <span className={b.id === ctx.userId ? "text-neon" : "text-ink"}>{b.username}</span>
              </div>
              {metrics.map((m) => {
                const va = Number(a[m.key] ?? 0);
                const vb = Number(b[m.key] ?? 0);
                const total = Math.max(1, Math.abs(va) + Math.abs(vb));
                const pa = (Math.max(0, va) / total) * 100;
                return (
                  <div key={m.label}>
                    <div className="mb-1 flex items-center justify-between font-mono text-sm tabular-nums">
                      <span className={cn("font-bold", va > vb && "text-neon")}>{va}</span>
                      <span className="text-[10px] uppercase tracking-[0.2em] text-faint">{m.label}</span>
                      <span className={cn("font-bold", vb > va && "text-neon")}>{vb}</span>
                    </div>
                    <div className="flex h-2 gap-0.5 overflow-hidden rounded-full bg-line">
                      <div className="h-full rounded-l-full bg-neon transition-all duration-700" style={{ width: `${va === 0 && vb === 0 ? 50 : pa}%` }} />
                      <div className="h-full flex-1 rounded-r-full bg-dim/60" />
                    </div>
                  </div>
                );
              })}
            </div>
          ) : (
            <EmptyState icon={Scale} title="Waiting for an opponent" />
          )}
        </Card>

        <Card>
          <CardHeader icon={Receipt} kicker="Every point is accounted for" title="Transaction ledger" />
          <ul className="max-h-[28rem] divide-y divide-line overflow-y-auto">
            {ledger.map((t) => (
              <li key={t.id} className="flex items-center gap-3 px-4 py-2.5 sm:px-5">
                <span className={cn("w-12 shrink-0 font-mono text-sm font-bold tabular-nums", t.amount > 0 ? "text-neon" : "text-alert")}>
                  {t.amount > 0 ? "+" : ""}
                  {t.amount}
                </span>
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm">{t.reason}</p>
                  <p className="font-mono text-[10px] uppercase tracking-wider text-faint">
                    {nameOf(t.user_id)} · {SOURCE_LABEL[t.source]} · {formatDateTime(t.created_at, settings.timezone)}
                  </p>
                </div>
              </li>
            ))}
            {ledger.length === 0 && (
              <li>
                <EmptyState icon={Receipt} title="No transactions yet" />
              </li>
            )}
          </ul>
        </Card>
      </div>
    </div>
  );
}
