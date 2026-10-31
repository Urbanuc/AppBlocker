import { CalendarRange, ChartLine } from "lucide-react";
import type { Metadata } from "next";
import { ParticipationGrid, PointsChart } from "@/components/stats/Charts";
import { Card, CardHeader, PageTitle, Stat } from "@/components/ui/primitives";
import { requireMember } from "@/lib/data";
import { loadSeries } from "@/lib/stats";

export const metadata: Metadata = { title: "Statistics" };

export default async function StatsPage() {
  const ctx = await requireMember();
  const { supabase, settings, players, today, progress } = ctx;
  const s = await loadSeries(supabase, settings, players, today);

  const totalPoints = players.reduce((a, p) => a + p.total_points, 0);
  const best = [...players].sort((a, b) => b.max_streak - a.max_streak)[0];
  const collector = [...players].sort((a, b) => b.achievements_count - a.achievements_count)[0];
  const successful = players.reduce((a, p) => a + p.successful_checkins, 0);
  const possible = players.length * (progress.phase === "pre" ? 0 : progress.elapsedDays);
  const series = players.map((p) => ({ id: p.id, username: p.username }));

  return (
    <div className="space-y-5">
      <PageTitle kicker="Intelligence report" title="Statistics" />
      <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-6">
        <Stat label="Group points" value={totalPoints} accent />
        <Stat label="Total check-ins" value={s.totalCheckins} sub={`${successful} successful`} />
        <Stat label="Participation" value={`${possible ? Math.round((successful / possible) * 100) : 0}%`} sub={`${successful}/${possible} player-days`} />
        <Stat label="Highest streak" value={best?.max_streak ?? 0} sub={best ? best.username : "—"} />
        <Stat label="Most badges" value={collector?.achievements_count ?? 0} sub={collector ? collector.username : "—"} />
        <Stat label="Side quests" value={players.reduce((a, p) => a + p.challenges_completed, 0)} sub="completed" />
      </div>

      <Card>
        <CardHeader icon={CalendarRange} kicker={`${s.allDays.length} days · tap a cell for details`} title="Daily participation" />
        <div className="p-4 sm:p-5">
          <ParticipationGrid players={series} days={s.allDays} cells={s.cells} today={today} />
        </div>
      </Card>

      <Card>
        <CardHeader icon={ChartLine} kicker="Cumulative · by challenge day" title="Point progression" />
        <div className="p-4 sm:p-5">
          <PointsChart players={series} days={s.playedDays} series={s.series} />
        </div>
      </Card>

      <div className="grid gap-4 md:grid-cols-2">
        {players.map((p) => {
          const x = s.perPlayer[p.id];
          return (
            <Card key={p.id}>
              <CardHeader kicker="Operative file" title={p.username} />
              <div className="grid grid-cols-2 gap-2 p-4 sm:grid-cols-3">
                <Stat label="Points" value={p.total_points} accent />
                <Stat label="Best streak" value={p.max_streak} />
                <Stat label="Skips" value={p.skipped_checkins} />
                <Stat label="Early reports" value={x.early} />
                <Stat label="Late reports" value={x.late} />
                <Stat label="Best day" value={`+${x.bestDay}`} />
                <Stat label="Drops opened" value={p.drops_viewed} />
                <Stat label="Bonus pts" value={x.bonus} />
                <Stat label="'Still standing'" value={x.standing} />
              </div>
            </Card>
          );
        })}
      </div>
    </div>
  );
}
