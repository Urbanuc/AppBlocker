import { ListChecks } from "lucide-react";
import type { Metadata } from "next";
import { ChallengeCard, type ChallengeView } from "@/components/challenges/ChallengeCard";
import { Card, EmptyState, PageTitle } from "@/components/ui/primitives";
import { requireMember } from "@/lib/data";
import { formatDateTime } from "@/lib/game";
import { signPaths } from "@/lib/media";
import type { ChallengeCompletion, DailyChallenge } from "@/lib/types";

export const metadata: Metadata = { title: "Daily Challenges" };

export default async function ChallengesPage() {
  const ctx = await requireMember();
  const { supabase, today, players, settings } = ctx;
  const [{ data: challenges }, { data: completions }, { data: rule }] = await Promise.all([
    supabase
      .from("daily_challenges")
      .select("*")
      .eq("is_published", true)
      .lte("challenge_date", today)
      .order("challenge_date", { ascending: false })
      .order("created_at", { ascending: false })
      .limit(60),
    supabase.from("challenge_completions").select("*"),
    supabase.from("point_rules").select("amount,is_active").eq("key", "daily_challenge").maybeSingle(),
  ]);

  const list = (challenges ?? []) as DailyChallenge[];
  const signed = await signPaths(supabase, list.map((c) => c.image_url));
  const byChallenge = new Map<string, ChallengeCompletion[]>();
  for (const c of (completions ?? []) as ChallengeCompletion[]) {
    byChallenge.set(c.challenge_id, [...(byChallenge.get(c.challenge_id) ?? []), c]);
  }
  const nameOf = (id: string) => players.find((p) => p.id === id)?.username ?? "?";
  const views: ChallengeView[] = list.map((c) => ({
    id: c.id,
    title: c.title,
    description: c.description,
    date: c.challenge_date,
    image: c.image_url ? (signed[c.image_url] ?? null) : null,
    isToday: c.challenge_date === today,
    completions: (byChallenge.get(c.id) ?? []).map((x) => ({
      userId: x.user_id,
      username: nameOf(x.user_id),
      response: x.response,
      at: formatDateTime(x.completed_at, settings.timezone),
    })),
  }));
  const todays = views.filter((v) => v.isToday);
  const past = views.filter((v) => !v.isToday);
  const points = rule?.is_active ? rule.amount : 0;

  return (
    <div className="space-y-6">
      <PageTitle kicker="Optional side quests" title="Daily Challenges" />
      <section>
        <h2 className="mb-3 font-mono text-[11px] uppercase tracking-[0.25em] text-neon">Active today</h2>
        {todays.length ? (
          <div className="grid gap-4 md:grid-cols-2">
            {todays.map((c) => (
              <ChallengeCard key={c.id} challenge={c} meId={ctx.userId} points={points} />
            ))}
          </div>
        ) : (
          <Card>
            <EmptyState icon={ListChecks} title="No challenge issued today">
              {ctx.isAdmin ? "Create one in Command → Challenges." : "Command has not issued a side quest today."}
            </EmptyState>
          </Card>
        )}
      </section>
      {past.length > 0 && (
        <section>
          <h2 className="mb-3 font-mono text-[11px] uppercase tracking-[0.25em] text-faint">Previous challenges</h2>
          <div className="grid gap-4 md:grid-cols-2">
            {past.map((c) => (
              <ChallengeCard key={c.id} challenge={c} meId={ctx.userId} points={points} />
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
