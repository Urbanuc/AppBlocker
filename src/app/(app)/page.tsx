import { ArrowRight, Archive, ChartColumn, ListChecks, Package, Radar, ShieldCheck, Trophy } from "lucide-react";
import type { Metadata } from "next";
import Link from "next/link";
import { Council } from "@/components/dashboard/Council";
import { PlayerCard } from "@/components/dashboard/PlayerCard";
import { StatusCard } from "@/components/dashboard/StatusCard";
import { Leaderboard } from "@/components/leaderboard/Leaderboard";
import { Badge, buttonClass, Card, CardHeader } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";
import { requireMember } from "@/lib/data";
import {
  buildLeaderboard,
  councilMessages,
  formatDateTime,
  groupSurvival,
  RESPONSES,
  statusMessage,
  survivalStatus,
} from "@/lib/game";
import type { PointTransaction } from "@/lib/types";

export const metadata: Metadata = { title: "Dashboard" };

export default async function DashboardPage() {
  const ctx = await requireMember();
  const { supabase, progress, players, settings, today } = ctx;

  const [{ data: drop }, { data: challenges }, { data: completions }, { data: feed }] = await Promise.all([
    supabase.from("daily_drops").select("id,title").eq("publication_date", today).eq("is_published", true).maybeSingle(),
    supabase.from("daily_challenges").select("id,title").eq("challenge_date", today).eq("is_published", true),
    supabase.from("challenge_completions").select("challenge_id").eq("user_id", ctx.userId),
    supabase.from("point_transactions").select("*").order("created_at", { ascending: false }).limit(6),
  ]);

  const board = buildLeaderboard(players);
  const survival = groupSurvival(players, progress);
  const doneIds = new Set((completions ?? []).map((c) => c.challenge_id));
  const openChallenges = (challenges ?? []).filter((c) => !doneIds.has(c.id));
  const me = ctx.me;
  const nameOf = (id: string) => players.find((p) => p.id === id)?.username ?? "?";

  return (
    <div className="space-y-5">
      <StatusCard name={settings.name} progress={progress} survival={survival} message={statusMessage(progress, players, survival)} />

      {/* today's orders */}
      <Card>
        <CardHeader icon={Radar} kicker={`Orders · ${today}`} title="Today's mission" />
        <div className="grid grid-cols-1 gap-3 p-4 sm:grid-cols-2 sm:p-5">
          <Link
            href="/drop"
            className={cn(
              "group flex min-w-0 items-center gap-4 rounded-xl border p-4 transition",
              me.today_response ? "border-line bg-base/60 hover:border-line-strong" : "border-neon/40 bg-neon/[0.06] hover:bg-neon/10",
            )}
          >
            <span className="grid size-11 shrink-0 place-items-center rounded-xl border border-line-strong bg-panel-2 text-neon">
              <Package className="size-5" aria-hidden />
            </span>
            <span className="min-w-0 flex-1">
              <span className="block font-mono text-[10px] uppercase tracking-[0.2em] text-faint">Daily drop &amp; check-in</span>
              <span className="block truncate font-semibold">
                {progress.phase !== "active"
                  ? progress.phase === "pre"
                    ? "Check-ins open on day 01"
                    : "Operation concluded"
                  : me.today_response
                    ? `Reported: ${RESPONSES[me.today_response].label}`
                    : drop
                      ? `New drop: ${drop.title}`
                      : "Report in for today"}
              </span>
            </span>
            {!me.today_response && progress.phase === "active" ? <Badge tone="warn">Pending</Badge> : <ArrowRight className="size-4 text-faint transition group-hover:translate-x-0.5" />}
          </Link>
          <Link href="/challenges" className="group flex min-w-0 items-center gap-4 rounded-xl border border-line bg-base/60 p-4 transition hover:border-line-strong">
            <span className="grid size-11 shrink-0 place-items-center rounded-xl border border-line-strong bg-panel-2 text-neon">
              <ListChecks className="size-5" aria-hidden />
            </span>
            <span className="min-w-0 flex-1">
              <span className="block font-mono text-[10px] uppercase tracking-[0.2em] text-faint">Side quests</span>
              <span className="block truncate font-semibold">
                {(challenges ?? []).length === 0
                  ? "No challenge issued today"
                  : openChallenges.length === 0
                    ? "All challenges completed"
                    : openChallenges[0].title}
              </span>
            </span>
            {openChallenges.length > 0 ? <Badge tone="neon">{openChallenges.length} open</Badge> : <ArrowRight className="size-4 text-faint transition group-hover:translate-x-0.5" />}
          </Link>
        </div>
      </Card>

      {/* operatives */}
      <div className="grid gap-4 md:grid-cols-2">
        {board.map((p, i) => (
          <PlayerCard key={p.id} player={p} isMe={p.id === ctx.userId} status={survivalStatus(p, progress)} index={i} />
        ))}
        {players.length < 2 && (
          <Card className="grid place-items-center border-dashed p-8 text-center">
            <div>
              <p className="font-mono text-xs uppercase tracking-[0.2em] text-dim">Seat 02 vacant</p>
              <p className="mt-2 text-sm text-faint">
                {ctx.isAdmin ? "Generate an invite code in Command to enlist your opponent." : "Waiting for the second operative."}
              </p>
              {ctx.isAdmin && (
                <Link href="/admin" className={cn(buttonClass("outline", "sm"), "mt-4")}>
                  <ShieldCheck className="size-4" aria-hidden /> Open command
                </Link>
              )}
            </div>
          </Card>
        )}
      </div>

      <div className="grid gap-5 lg:grid-cols-[1.25fr_1fr]">
        <Card className="overflow-hidden">
          <CardHeader
            icon={Trophy}
            kicker="Live standings"
            title="Leaderboard"
            action={
              <Link href="/leaderboard" className={buttonClass("ghost", "sm")}>
                Full intel <ArrowRight className="size-3.5" aria-hidden />
              </Link>
            }
          />
          <Leaderboard entries={board} meId={ctx.userId} compact />
          <div className="border-t border-line px-4 py-3 sm:px-5">
            <p className="mb-2 font-mono text-[10px] uppercase tracking-[0.2em] text-faint">Latest ledger entries</p>
            <ul className="space-y-1.5">
              {((feed ?? []) as PointTransaction[]).map((t) => (
                <li key={t.id} className="flex items-center gap-3 text-sm">
                  <span className={cn("w-12 shrink-0 font-mono font-bold tabular-nums", t.amount > 0 ? "text-neon" : "text-alert")}>
                    {t.amount > 0 ? "+" : ""}
                    {t.amount}
                  </span>
                  <span className="min-w-0 flex-1 truncate text-dim">
                    <span className="text-ink">{nameOf(t.user_id)}</span> · {t.reason}
                  </span>
                  <span className="hidden shrink-0 font-mono text-[10px] text-faint sm:block">{formatDateTime(t.created_at, settings.timezone)}</span>
                </li>
              ))}
              {(feed ?? []).length === 0 && <li className="text-sm text-faint">No points recorded yet. The ledger awaits.</li>}
            </ul>
          </div>
        </Card>
        <Council messages={councilMessages(progress, players, ctx.userId)} />
      </div>

      {/* quick access (important on mobile where the bottom bar has 5 slots) */}
      <div className="grid grid-cols-3 gap-3">
        {[
          { href: "/challenges", label: "Challenges", icon: ListChecks },
          { href: "/stats", label: "Statistics", icon: ChartColumn },
          { href: "/archive", label: "Archive", icon: Archive },
        ].map((l) => (
          <Link
            key={l.href}
            href={l.href}
            className="flex flex-col items-center gap-2 rounded-2xl border border-line bg-panel/80 px-3 py-4 text-center transition hover:border-neon/40 hover:text-neon"
          >
            <l.icon className="size-5 text-neon" aria-hidden />
            <span className="font-mono text-[11px] uppercase tracking-[0.15em]">{l.label}</span>
          </Link>
        ))}
      </div>
    </div>
  );
}
