import { ChevronRight, History, IdCard, LogOut, Receipt, ShieldCheck } from "lucide-react";
import type { Metadata } from "next";
import Link from "next/link";
import { logout } from "@/app/actions/auth";
import { AvatarForm, ProfileForm } from "@/components/profile/ProfileForms";
import { SECONDARY_LINKS } from "@/components/shell/links";
import { Badge, Button, Card, CardHeader, PageTitle, Stat } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";
import { requireMember } from "@/lib/data";
import { buildLeaderboard, formatDate, formatDateTime, RESPONSES } from "@/lib/game";
import type { DailyCheckin, PointTransaction } from "@/lib/types";

export const metadata: Metadata = { title: "Profile" };

export default async function ProfilePage() {
  const ctx = await requireMember();
  const { supabase, me, settings, players, isAdmin } = ctx;
  const [{ data: tx }, { data: checkins }] = await Promise.all([
    supabase.from("point_transactions").select("*").eq("user_id", ctx.userId).order("created_at", { ascending: false }).limit(40),
    supabase.from("daily_checkins").select("*").eq("user_id", ctx.userId).order("challenge_date", { ascending: false }).limit(40),
  ]);
  const entry = buildLeaderboard(players).find((p) => p.id === ctx.userId)!;
  const links = [...SECONDARY_LINKS, ...(isAdmin ? [{ href: "/admin", label: "Command", icon: ShieldCheck }] : [])];

  return (
    <div className="space-y-5">
      <PageTitle kicker="Personnel file" title="Profile">
        <Badge tone="neon">{entry.label}</Badge>
      </PageTitle>

      <div className="grid gap-5 lg:grid-cols-[1fr_1.2fr]">
        <Card>
          <CardHeader icon={IdCard} kicker={isAdmin ? "Administrator" : "Operative"} title="Dossier" />
          <div className="space-y-6 p-4 sm:p-5">
            <AvatarForm username={me.username} src={me.avatar_signed ?? null} />
            <ProfileForm username={me.username} title={me.player_title} />
          </div>
        </Card>
        <div className="space-y-5">
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
            <Stat label="Points" value={me.total_points} accent />
            <Stat label="Rank" value={`#${entry.position}`} sub={entry.tier} />
            <Stat label="Streak" value={me.current_streak} sub={`best ${me.max_streak}`} />
            <Stat label="Days survived" value={me.successful_checkins} />
            <Stat label="Achievements" value={me.achievements_count} />
            <Stat label="Challenges" value={me.challenges_completed} />
          </div>
          <Card className="lg:hidden">
            <ul className="divide-y divide-line">
              {links.map((l) => (
                <li key={l.href}>
                  <Link href={l.href} className="flex items-center gap-3 px-4 py-3.5 transition hover:bg-panel-2">
                    <l.icon className="size-4 text-neon" aria-hidden />
                    <span className="flex-1 text-sm font-medium uppercase tracking-[0.1em]">{l.label}</span>
                    <ChevronRight className="size-4 text-faint" aria-hidden />
                  </Link>
                </li>
              ))}
            </ul>
          </Card>
          <Card>
            <CardHeader icon={Receipt} kicker="Your ledger" title="Point history" />
            <ul className="max-h-80 divide-y divide-line overflow-y-auto">
              {((tx ?? []) as PointTransaction[]).map((t) => (
                <li key={t.id} className="flex items-center gap-3 px-4 py-2.5 sm:px-5">
                  <span className={cn("w-12 font-mono text-sm font-bold tabular-nums", t.amount > 0 ? "text-neon" : "text-alert")}>
                    {t.amount > 0 ? "+" : ""}
                    {t.amount}
                  </span>
                  <span className="min-w-0 flex-1 truncate text-sm">{t.reason}</span>
                  <span className="font-mono text-[10px] text-faint">{formatDateTime(t.created_at, settings.timezone)}</span>
                </li>
              ))}
              {(tx ?? []).length === 0 && <li className="px-5 py-6 text-center text-sm text-faint">No points yet.</li>}
            </ul>
          </Card>
        </div>
      </div>

      <Card>
        <CardHeader icon={History} kicker="Field reports" title="Check-in history" />
        <ul className="grid gap-px bg-line sm:grid-cols-2 lg:grid-cols-3">
          {((checkins ?? []) as DailyCheckin[]).map((c) => (
            <li key={c.id} className="flex items-center justify-between gap-3 bg-panel px-4 py-3">
              <span className="font-mono text-xs text-dim">{formatDate(c.challenge_date)}</span>
              <Badge tone={RESPONSES[c.response].success ? "ok" : "danger"}>
                {RESPONSES[c.response].short}
                {c.revision > 1 && " · amended"}
              </Badge>
            </li>
          ))}
          {(checkins ?? []).length === 0 && <li className="bg-panel px-5 py-6 text-center text-sm text-faint sm:col-span-3">No reports filed yet.</li>}
        </ul>
      </Card>

      <form action={logout} className="lg:hidden">
        <Button type="submit" variant="danger" className="w-full">
          <LogOut className="size-4" aria-hidden /> Log out
        </Button>
      </form>
    </div>
  );
}
