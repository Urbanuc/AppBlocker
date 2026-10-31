import { Archive, Award, Crown, FileLock2, Medal } from "lucide-react";
import type { Metadata } from "next";
import { AchievementIcon } from "@/components/icons";
import { Leaderboard } from "@/components/leaderboard/Leaderboard";
import { PointsChart } from "@/components/stats/Charts";
import { Avatar, Badge, Card, CardHeader, PageTitle, Stat } from "@/components/ui/primitives";
import { requireMember } from "@/lib/data";
import { addDays, buildLeaderboard, formatDate } from "@/lib/game";
import { loadSeries } from "@/lib/stats";
import type { Achievement, PlayerStats, UserAchievement } from "@/lib/types";

export const metadata: Metadata = { title: "November Archive" };

interface AwardDef {
  title: string;
  blurb: string;
  score: (p: PlayerStats, x: { early: number; late: number; bonus: number; standing: number }) => number;
}

const AWARDS: AwardDef[] = [
  { title: "THE MONK", blurb: "Longest unbroken streak.", score: (p) => p.max_streak },
  { title: "EARLY RISER", blurb: "Most reports before breakfast.", score: (_, x) => x.early },
  { title: "NIGHT SHIFT SUPERVISOR", blurb: "Most late-night reports. Go to sleep.", score: (_, x) => x.late },
  { title: "THE COLLECTOR", blurb: "Most achievements hoarded.", score: (p) => p.achievements_count },
  { title: "SIDE QUEST ADDICT", blurb: "Most daily challenges completed.", score: (p) => p.challenges_completed },
  { title: "BARELY HANGING ON", blurb: "Most 'still standing' reports.", score: (_, x) => x.standing },
  { title: "COMMAND'S FAVORITE", blurb: "Most bonus points from the admin. Suspicious.", score: (_, x) => x.bonus },
  { title: "MOST LIKELY TO HIT SKIP", blurb: "Most skipped days. Honesty award.", score: (p) => p.skipped_checkins },
];

export default async function ArchivePage() {
  const ctx = await requireMember();
  const { supabase, settings, players, today, progress } = ctx;
  const final = progress.phase === "ended";
  const [s, { data: catalog }, { data: unlocks }] = await Promise.all([
    loadSeries(supabase, settings, players, today),
    supabase.from("achievements").select("*").order("sort_order"),
    supabase.from("user_achievements").select("*"),
  ]);
  const board = buildLeaderboard(players);
  const champion = board[0];
  const tie = board.length > 1 && board[0].total_points === board[1].total_points;
  const achievements = new Map(((catalog ?? []) as Achievement[]).map((a) => [a.id, a]));
  const unlocked = (unlocks ?? []) as UserAchievement[];

  const awards = AWARDS.map((a) => {
    const scored = players.map((p) => ({ p, v: a.score(p, s.perPlayer[p.id]) })).sort((x, y) => y.v - x.v);
    const winner = scored[0];
    const isTie = scored.length > 1 && scored[0].v === scored[1].v;
    return { ...a, winner: !winner || winner.v <= 0 ? null : isTie ? "TIE" : winner.p.username, value: winner?.v ?? 0 };
  });

  return (
    <div className="space-y-5">
      <PageTitle kicker={final ? "Season closed" : `Provisional · finalizes ${formatDate(addDays(settings.end_date, 1))}`} title="November Archive">
        <Badge tone={final ? "neon" : "warn"} dot>
          {final ? "Final record" : "Provisional"}
        </Badge>
      </PageTitle>

      {!final && (
        <Card className="flex items-start gap-4 p-4 sm:p-5">
          <FileLock2 className="mt-0.5 size-5 shrink-0 text-amber" aria-hidden />
          <p className="text-sm text-dim">
            The archive is sealed until the operation concludes. Below is a <span className="text-ink">provisional</span> report based on live data — standings
            may still change.
          </p>
        </Card>
      )}

      {champion && (
        <Card glow="neon" className="brackets overflow-hidden">
          <div className="bg-grid-fine flex flex-col items-center gap-3 p-6 text-center sm:p-8">
            <Crown className="size-8 text-neon" aria-hidden />
            <p className="font-mono text-[10px] uppercase tracking-[0.3em] text-faint">{final ? "Champion of" : "Currently leading"} {settings.name}</p>
            {tie ? (
              <h2 className="text-3xl font-bold uppercase tracking-[0.12em]">Deadlock</h2>
            ) : (
              <>
                <Avatar name={champion.username} src={champion.avatar_signed} size="xl" me />
                <h2 className="text-glow text-3xl font-bold uppercase tracking-[0.12em]">{champion.username}</h2>
              </>
            )}
            <p className="font-mono text-sm text-dim">
              {tie ? `Both operatives at ${champion.total_points} points.` : `${champion.total_points} points · ${champion.label}`}
            </p>
          </div>
        </Card>
      )}

      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Group points" value={players.reduce((a, p) => a + p.total_points, 0)} accent />
        <Stat label="Successful days" value={players.reduce((a, p) => a + p.successful_checkins, 0)} />
        <Stat label="Achievements" value={unlocked.length} />
        <Stat label="Challenge length" value={`${progress.totalDays}d`} />
      </div>

      <Card className="overflow-hidden">
        <CardHeader icon={Archive} kicker="Final standings" title="Leaderboard" />
        <Leaderboard entries={board} meId={ctx.userId} />
      </Card>

      <Card>
        <CardHeader icon={Medal} kicker="Ceremony" title="End-of-season awards" />
        <ul className="grid gap-3 p-4 sm:grid-cols-2 sm:p-5 xl:grid-cols-4">
          {awards.map((a) => (
            <li key={a.title} className="rounded-xl border border-line bg-base/60 p-4">
              <p className="font-mono text-[10px] uppercase tracking-[0.2em] text-neon">{a.title}</p>
              <p className="mt-2 text-lg font-bold">{a.winner ?? "Unclaimed"}</p>
              <p className="mt-1 text-xs text-dim">{a.blurb}</p>
              {a.winner && <p className="mt-2 font-mono text-[10px] text-faint">Score: {a.value}</p>}
            </li>
          ))}
        </ul>
      </Card>

      <Card>
        <CardHeader kicker="Season curve" title="Point progression" />
        <div className="p-4 sm:p-5">
          <PointsChart players={players.map((p) => ({ id: p.id, username: p.username }))} days={s.playedDays} series={s.series} />
        </div>
      </Card>

      <div className="grid gap-4 md:grid-cols-2">
        {board.map((p) => (
          <Card key={p.id}>
            <CardHeader icon={Award} kicker={`#${p.position} · ${p.tier}`} title={p.username} />
            <div className="grid grid-cols-3 gap-2 p-4">
              <Stat label="Points" value={p.total_points} accent />
              <Stat label="Days" value={`${p.successful_checkins}/${progress.totalDays}`} />
              <Stat label="Best streak" value={p.max_streak} />
            </div>
            <div className="flex flex-wrap gap-2 px-4 pb-4">
              {unlocked
                .filter((u) => u.user_id === p.id)
                .map((u) => achievements.get(u.achievement_id))
                .filter((a): a is Achievement => Boolean(a))
                .map((a) => (
                  <span key={a.id} className="inline-flex items-center gap-1.5 rounded-lg border border-neon/30 bg-neon/5 px-2 py-1 font-mono text-[10px] uppercase text-neon" title={a.description}>
                    <AchievementIcon name={a.icon} className="size-3" />
                    {a.name}
                  </span>
                ))}
              {p.achievements_count === 0 && <span className="text-sm text-faint">No achievements. A quiet season.</span>}
            </div>
          </Card>
        ))}
      </div>
    </div>
  );
}
