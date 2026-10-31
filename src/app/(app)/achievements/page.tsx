import type { Metadata } from "next";
import { AchievementGrid, type AchievementView } from "@/components/achievements/AchievementGrid";
import { ProgressBar } from "@/components/ui/client";
import { Card, PageTitle } from "@/components/ui/primitives";
import { requireMember } from "@/lib/data";
import { achievementProgress, CONDITION_LABELS, formatDateTime } from "@/lib/game";
import type { Achievement, UserAchievement } from "@/lib/types";

export const metadata: Metadata = { title: "Achievements" };

export default async function AchievementsPage() {
  const ctx = await requireMember();
  const { supabase, me, other, settings, progress } = ctx;
  const [{ data: catalog }, { data: unlocks }] = await Promise.all([
    supabase.from("achievements").select("*").order("sort_order"),
    supabase.from("user_achievements").select("*"),
  ]);
  const all = (unlocks ?? []) as UserAchievement[];
  const mine = new Map(all.filter((u) => u.user_id === ctx.userId).map((u) => [u.achievement_id, u]));
  const theirs = new Set(all.filter((u) => u.user_id !== ctx.userId).map((u) => u.achievement_id));

  const items: AchievementView[] = ((catalog ?? []) as Achievement[])
    .filter((a) => a.is_active || mine.has(a.id))
    .map((a) => {
      let condition = CONDITION_LABELS[a.condition_type];
      if (["streak", "total_checkins", "total_points", "achievement_count", "daily_challenges", "drops_viewed"].includes(a.condition_type)) {
        condition += ` ≥ ${a.condition_value}`;
      }
      if (a.condition_type === "night_owl") condition += ` (${settings.night_owl_start_hour}:00–${settings.night_owl_end_hour}:00)`;
      if (a.condition_type === "early_bird") condition += ` (before ${settings.early_bird_hour}:00)`;
      const u = mine.get(a.id);
      return {
        id: a.id,
        name: a.name,
        description: a.description,
        icon: a.icon,
        points_reward: a.points_reward,
        condition,
        unlockedAt: u ? formatDateTime(u.unlocked_at, settings.timezone) : null,
        otherUnlocked: theirs.has(a.id),
        progress: achievementProgress(a, me, progress.totalDays),
      };
    });

  const count = items.filter((i) => i.unlockedAt).length;
  const pct = items.length ? Math.round((count / items.length) * 100) : 0;

  return (
    <div className="space-y-5">
      <PageTitle kicker="Service record" title="Achievements" />
      <Card className="p-4 sm:p-5">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="font-mono text-[10px] uppercase tracking-[0.2em] text-faint">Unlocked</p>
            <p className="font-mono text-4xl font-bold text-neon text-glow">
              {count}
              <span className="text-lg text-faint"> / {items.length}</span>
            </p>
          </div>
          {other && (
            <p className="font-mono text-xs uppercase tracking-[0.15em] text-dim">
              {other.username}: <span className="text-ink">{other.achievements_count}</span> unlocked
            </p>
          )}
        </div>
        <ProgressBar value={pct} className="mt-4" label="Achievements unlocked" />
      </Card>
      <AchievementGrid items={items} otherName={other?.username ?? null} />
    </div>
  );
}
