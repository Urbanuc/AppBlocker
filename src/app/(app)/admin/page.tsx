import { Award, ClipboardList, Coins, Gauge, ListChecks, Package, Settings2, UserPlus } from "lucide-react";
import type { Metadata } from "next";
import Link from "next/link";
import {
  AchievementEditor,
  AchievementRow,
  BonusForm,
  ChallengeRow,
  CreateChallengeForm,
  CreateDropForm,
  DropRow,
  GrantAchievementForm,
  InvitePanel,
  RecalcButton,
  RuleRow,
  SettingsForm,
} from "@/components/admin/AdminForms";
import { Badge, Card, CardHeader, EmptyState, PageTitle, Stat } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";
import { requireAdmin } from "@/lib/data";
import { formatDate, formatDateTime, RESPONSES, survivalStatus } from "@/lib/game";
import { signPaths } from "@/lib/media";
import type {
  Achievement,
  ChallengeCompletion,
  CheckinAudit,
  DailyChallenge,
  DailyCheckin,
  DailyDrop,
  PointRule,
  PointTransaction,
  UserAchievement,
} from "@/lib/types";

export const metadata: Metadata = { title: "Command" };

const TABS = [
  { id: "overview", label: "Overview", icon: Gauge },
  { id: "drops", label: "Drops", icon: Package },
  { id: "challenges", label: "Challenges", icon: ListChecks },
  { id: "points", label: "Points", icon: Coins },
  { id: "achievements", label: "Achievements", icon: Award },
  { id: "settings", label: "Settings", icon: Settings2 },
  { id: "history", label: "History", icon: ClipboardList },
] as const;
type Tab = (typeof TABS)[number]["id"];

export default async function AdminPage({ searchParams }: PageProps<"/admin">) {
  await requireAdmin();
  const params = await searchParams;
  const tab: Tab = TABS.some((t) => t.id === params.tab) ? (params.tab as Tab) : "overview";

  return (
    <div className="space-y-5">
      <PageTitle kicker="Administrator clearance" title="Command">
        <Badge tone="neon" dot>
          Admin
        </Badge>
      </PageTitle>
      <nav className="scrollbar-none -mx-4 flex gap-1.5 overflow-x-auto px-4 sm:mx-0 sm:px-0" aria-label="Command sections">
        {TABS.map((t) => (
          <Link
            key={t.id}
            href={t.id === "overview" ? "/admin" : `/admin?tab=${t.id}`}
            aria-current={tab === t.id ? "page" : undefined}
            className={cn(
              "flex h-9 shrink-0 items-center gap-2 rounded-xl border px-3 font-mono text-[11px] uppercase tracking-[0.15em] transition",
              tab === t.id ? "border-neon/40 bg-neon/10 text-neon" : "border-line bg-panel text-dim hover:text-ink",
            )}
          >
            <t.icon className="size-3.5" aria-hidden /> {t.label}
          </Link>
        ))}
      </nav>
      {tab === "overview" && <Overview />}
      {tab === "drops" && <Drops />}
      {tab === "challenges" && <Challenges />}
      {tab === "points" && <Points />}
      {tab === "achievements" && <Achievements />}
      {tab === "settings" && <Settings />}
      {tab === "history" && <History />}
    </div>
  );
}

async function Overview() {
  const { players, progress, settings } = await requireAdmin();
  return (
    <div className="space-y-5">
      <div className="grid gap-4 md:grid-cols-2">
        {players.map((p) => {
          const st = survivalStatus(p, progress);
          return (
            <Card key={p.id}>
              <CardHeader kicker={p.role === "admin" ? "Administrator" : "Operative"} title={p.username} action={<Badge tone={st.tone} dot>{st.label}</Badge>} />
              <div className="grid grid-cols-3 gap-2 p-4">
                <Stat label="Points" value={p.total_points} accent />
                <Stat label="Streak" value={p.current_streak} sub={`best ${p.max_streak}`} />
                <Stat label="Days" value={p.successful_checkins} sub={`${p.skipped_checkins} skipped`} />
                <Stat label="Badges" value={p.achievements_count} />
                <Stat label="Quests" value={p.challenges_completed} />
                <Stat label="Today" value={p.today_response ? RESPONSES[p.today_response].short : "—"} />
              </div>
            </Card>
          );
        })}
      </div>
      <div className="grid gap-5 lg:grid-cols-2">
        <Card>
          <CardHeader icon={UserPlus} kicker={`${players.length}/2 seats filled`} title="Invite operative" />
          <div className="p-4 sm:p-5">
            <InvitePanel seatsLeft={2 - players.length} />
          </div>
        </Card>
        <Card>
          <CardHeader icon={Gauge} kicker="Maintenance" title="Operation status" />
          <div className="space-y-3 p-4 text-sm text-dim sm:p-5">
            <p>
              {settings.name}: <span className="text-ink">{formatDate(settings.start_date)}</span> → <span className="text-ink">{formatDate(settings.end_date)}</span> ({progress.totalDays} days, {settings.timezone})
            </p>
            <p>Points are always computed in the database. Reconciling is idempotent and only fixes drift, e.g. after editing rules.</p>
            <RecalcButton />
          </div>
        </Card>
      </div>
    </div>
  );
}

async function Drops() {
  const { supabase, today } = await requireAdmin();
  const { data } = await supabase.from("daily_drops").select("*").order("publication_date", { ascending: false });
  const drops = (data ?? []) as DailyDrop[];
  const signed = await signPaths(supabase, drops.map((d) => d.image_url));
  for (const d of drops) d.image_signed = d.image_url ? (signed[d.image_url] ?? null) : null;
  return (
    <div className="grid gap-5 lg:grid-cols-[1fr_1.2fr] lg:items-start">
      <Card>
        <CardHeader icon={Package} kicker="One per day" title="New daily drop" />
        <div className="p-4 sm:p-5">
          <CreateDropForm today={today} />
        </div>
      </Card>
      <Card>
        <CardHeader kicker={`${drops.length} total`} title="All drops" />
        {drops.length ? (
          <ul className="divide-y divide-line">
            {drops.map((d) => (
              <DropRow key={d.id} drop={d} today={today} />
            ))}
          </ul>
        ) : (
          <EmptyState icon={Package} title="No drops yet" />
        )}
      </Card>
    </div>
  );
}

async function Challenges() {
  const { supabase, today } = await requireAdmin();
  const [{ data }, { data: completions }] = await Promise.all([
    supabase.from("daily_challenges").select("*").order("challenge_date", { ascending: false }),
    supabase.from("challenge_completions").select("challenge_id"),
  ]);
  const counts = new Map<string, number>();
  for (const c of (completions ?? []) as Pick<ChallengeCompletion, "challenge_id">[]) counts.set(c.challenge_id, (counts.get(c.challenge_id) ?? 0) + 1);
  const list = (data ?? []) as DailyChallenge[];
  return (
    <div className="grid gap-5 lg:grid-cols-[1fr_1.2fr] lg:items-start">
      <Card>
        <CardHeader icon={ListChecks} kicker="Optional side quests" title="New challenge" />
        <div className="p-4 sm:p-5">
          <CreateChallengeForm today={today} />
        </div>
      </Card>
      <Card>
        <CardHeader kicker={`${list.length} total`} title="All challenges" />
        {list.length ? (
          <ul className="divide-y divide-line">
            {list.map((c) => (
              <ChallengeRow key={c.id} challenge={c} today={today} completions={counts.get(c.id) ?? 0} />
            ))}
          </ul>
        ) : (
          <EmptyState icon={ListChecks} title="No challenges yet" />
        )}
      </Card>
    </div>
  );
}

async function Points() {
  const { supabase, players, settings } = await requireAdmin();
  const [{ data: rules }, { data: tx }] = await Promise.all([
    supabase.from("point_rules").select("*").order("amount"),
    supabase.from("point_transactions").select("*").order("created_at", { ascending: false }).limit(150),
  ]);
  const nameOf = (id: string | null) => players.find((p) => p.id === id)?.username ?? "system";
  return (
    <div className="space-y-5">
      <div className="grid gap-5 lg:grid-cols-[1fr_1.4fr] lg:items-start">
        <Card>
          <CardHeader icon={Coins} kicker="Recorded with a reason" title="Award bonus points" />
          <div className="p-4 sm:p-5">
            <BonusForm players={players.map((p) => ({ id: p.id, username: p.username }))} />
          </div>
        </Card>
        <Card>
          <CardHeader kicker="Applied to new awards" title="Point rules" />
          <div className="divide-y divide-line">
            {((rules ?? []) as PointRule[]).map((r) => (
              <RuleRow key={r.key} rule={r} />
            ))}
          </div>
        </Card>
      </div>
      <Card>
        <CardHeader kicker="Last 150" title="Transaction history" />
        <div className="overflow-x-auto">
          <table className="w-full min-w-[640px] text-sm">
            <thead className="font-mono text-[10px] uppercase tracking-[0.15em] text-faint">
              <tr className="border-b border-line text-left">
                <th className="px-5 py-2 font-normal">When</th>
                <th className="px-3 py-2 font-normal">Operative</th>
                <th className="px-3 py-2 text-right font-normal">Amount</th>
                <th className="px-3 py-2 font-normal">Source</th>
                <th className="px-3 py-2 font-normal">Reason</th>
                <th className="px-5 py-2 font-normal">By</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-line">
              {((tx ?? []) as PointTransaction[]).map((t) => (
                <tr key={t.id}>
                  <td className="whitespace-nowrap px-5 py-2 font-mono text-xs text-dim">{formatDateTime(t.created_at, settings.timezone)}</td>
                  <td className="px-3 py-2">{nameOf(t.user_id)}</td>
                  <td className={cn("px-3 py-2 text-right font-mono font-bold", t.amount > 0 ? "text-neon" : "text-alert")}>
                    {t.amount > 0 ? "+" : ""}
                    {t.amount}
                  </td>
                  <td className="px-3 py-2 font-mono text-xs uppercase text-dim">{t.source}</td>
                  <td className="px-3 py-2 text-dim">{t.reason}</td>
                  <td className="px-5 py-2 text-xs text-faint">{t.awarded_by ? nameOf(t.awarded_by) : "system"}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>
    </div>
  );
}

async function Achievements() {
  const { supabase, players } = await requireAdmin();
  const [{ data: catalog }, { data: unlocks }] = await Promise.all([
    supabase.from("achievements").select("*").order("sort_order"),
    supabase.from("user_achievements").select("*"),
  ]);
  const list = (catalog ?? []) as Achievement[];
  const holders = (id: string) =>
    ((unlocks ?? []) as UserAchievement[]).filter((u) => u.achievement_id === id).map((u) => players.find((p) => p.id === u.user_id)?.username ?? "?");
  const roster = players.map((p) => ({ id: p.id, username: p.username }));
  return (
    <div className="grid gap-5 lg:grid-cols-[1.3fr_1fr] lg:items-start">
      <Card>
        <CardHeader icon={Award} kicker={`${list.length} in catalog`} title="Manage achievements" />
        <ul className="divide-y divide-line">
          {list.map((a) => (
            <AchievementRow key={a.id} achievement={a} holders={holders(a.id)} />
          ))}
        </ul>
      </Card>
      <div className="space-y-5">
        <Card>
          <CardHeader kicker="Special / manual awards" title="Grant achievement" />
          <div className="p-4 sm:p-5">
            <GrantAchievementForm players={roster} achievements={list} />
          </div>
        </Card>
        <Card>
          <CardHeader kicker="Custom" title="New achievement" />
          <div className="p-4 sm:p-5">
            <AchievementEditor />
          </div>
        </Card>
      </div>
    </div>
  );
}

async function Settings() {
  const { settings } = await requireAdmin();
  return (
    <Card className="max-w-3xl">
      <CardHeader icon={Settings2} kicker="Operation parameters" title="Challenge settings" />
      <div className="p-4 sm:p-5">
        <SettingsForm settings={settings} />
      </div>
    </Card>
  );
}

async function History() {
  const { supabase, players, settings } = await requireAdmin();
  const [{ data: checkins }, { data: audit }] = await Promise.all([
    supabase.from("daily_checkins").select("*").order("challenge_date", { ascending: false }).limit(200),
    supabase.from("checkin_audit").select("*").order("changed_at", { ascending: false }).limit(200),
  ]);
  const nameOf = (id: string | null) => players.find((p) => p.id === id)?.username ?? "?";
  return (
    <div className="grid gap-5 lg:grid-cols-2 lg:items-start">
      <Card>
        <CardHeader kicker="All operatives" title="Check-in history" />
        <ul className="divide-y divide-line">
          {((checkins ?? []) as DailyCheckin[]).map((c) => (
            <li key={c.id} className="flex items-center gap-3 px-4 py-2.5 sm:px-5">
              <span className="w-24 font-mono text-xs text-dim">{formatDate(c.challenge_date)}</span>
              <span className="flex-1 text-sm">{nameOf(c.user_id)}</span>
              <Badge tone={RESPONSES[c.response].success ? "ok" : "danger"}>{RESPONSES[c.response].short}</Badge>
              <span className="hidden font-mono text-[10px] text-faint sm:block">{formatDateTime(c.created_at, settings.timezone)}</span>
            </li>
          ))}
          {(checkins ?? []).length === 0 && <EmptyState icon={ClipboardList} title="No check-ins yet" />}
        </ul>
      </Card>
      <Card>
        <CardHeader kicker="Immutable" title="Audit log" />
        <ul className="divide-y divide-line">
          {((audit ?? []) as CheckinAudit[]).map((a) => (
            <li key={a.id} className="px-4 py-2.5 text-sm sm:px-5">
              <p>
                <span className="font-medium">{nameOf(a.user_id)}</span>{" "}
                <span className="text-dim">
                  {a.old_response ? `${RESPONSES[a.old_response].short} → ${RESPONSES[a.new_response].short}` : `filed ${RESPONSES[a.new_response].short}`} for{" "}
                  {formatDate(a.challenge_date)}
                </span>
              </p>
              <p className="font-mono text-[10px] text-faint">
                {formatDateTime(a.changed_at, settings.timezone)}
                {a.reason && ` · “${a.reason}”`}
              </p>
            </li>
          ))}
          {(audit ?? []).length === 0 && <EmptyState icon={ClipboardList} title="Audit log empty" />}
        </ul>
      </Card>
    </div>
  );
}
