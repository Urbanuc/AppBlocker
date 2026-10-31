import { Clock, PackageX, Radio } from "lucide-react";
import type { Metadata } from "next";
import { CheckinPanel } from "@/components/drop/CheckinPanel";
import { DropHistory } from "@/components/drop/DropHistory";
import { DropViewer } from "@/components/drop/DropViewer";
import { Badge, Card, CardHeader, EmptyState, PageTitle } from "@/components/ui/primitives";
import { requireMember } from "@/lib/data";
import { formatDate, pad2, RESPONSES } from "@/lib/game";
import { signPaths } from "@/lib/media";
import type { CheckinAudit, DailyCheckin, DailyDrop } from "@/lib/types";

export const metadata: Metadata = { title: "Daily Drop" };

export default async function DropPage() {
  const ctx = await requireMember();
  const { supabase, today, progress, settings, other } = ctx;

  const [{ data: drops }, { data: views }, { data: checkin }, { data: audit }, { data: rule }] = await Promise.all([
    supabase
      .from("daily_drops")
      .select("*")
      .eq("is_published", true)
      .lte("publication_date", today)
      .order("publication_date", { ascending: false })
      .limit(60),
    supabase.from("drop_views").select("drop_id").eq("user_id", ctx.userId),
    supabase.from("daily_checkins").select("*").eq("user_id", ctx.userId).eq("challenge_date", today).maybeSingle<DailyCheckin>(),
    supabase.from("checkin_audit").select("*").eq("user_id", ctx.userId).eq("challenge_date", today).order("changed_at"),
    supabase.from("point_rules").select("amount,is_active").eq("key", "daily_checkin").maybeSingle(),
  ]);

  const list = (drops ?? []) as DailyDrop[];
  const signed = await signPaths(supabase, list.map((d) => d.image_url));
  for (const d of list) d.image_signed = d.image_url ? (signed[d.image_url] ?? null) : null;

  const todayDrop = list.find((d) => d.publication_date === today) ?? null;
  const history = list.filter((d) => d.publication_date !== today);
  const viewedIds = (views ?? []).map((v) => v.drop_id as string);
  const viewedToday = todayDrop ? viewedIds.includes(todayDrop.id) || todayDrop.created_by === ctx.userId : true;

  let lockedReason: string | undefined;
  if (progress.isPaused) lockedReason = "The operation is paused by command. Check-ins are disabled.";
  else if (progress.phase === "pre") lockedReason = `Check-ins open on ${formatDate(settings.start_date)} — ${progress.daysUntilStart} day(s) to go.`;
  else if (progress.phase === "ended") lockedReason = "The operation has concluded. Check-ins are closed.";
  else if (!viewedToday) lockedReason = "Open today's drop first. Then report in.";

  return (
    <div className="space-y-5">
      <PageTitle kicker={progress.phase === "active" ? `Day ${pad2(progress.day)} · ${formatDate(today)}` : formatDate(today)} title="Daily Drop">
        {other && (
          <Badge tone={other.today_response ? (RESPONSES[other.today_response].success ? "ok" : "danger") : "warn"} dot>
            {other.username}: {other.today_response ? "Reported" : "Not reported"}
          </Badge>
        )}
      </PageTitle>

      <div className="grid gap-5 lg:grid-cols-[1.3fr_1fr] lg:items-start">
        {todayDrop ? (
          <DropViewer drop={todayDrop} viewed={viewedToday} />
        ) : (
          <Card>
            <EmptyState icon={progress.phase === "pre" ? Clock : PackageX} title={progress.phase === "pre" ? "Operation not yet live" : "No drop today"}>
              {progress.phase === "pre"
                ? `The first drop arrives on ${formatDate(settings.start_date)}.`
                : ctx.isAdmin
                  ? "You haven't scheduled a drop for today. Head to Command → Drops."
                  : "Command has not issued a drop today. You can still report in."}
            </EmptyState>
          </Card>
        )}
        <CheckinPanel
          checkin={checkin ?? null}
          audit={(audit ?? []) as CheckinAudit[]}
          locked={Boolean(lockedReason) && !checkin}
          lockedReason={lockedReason}
          timezone={settings.timezone}
          pointsPerCheckin={rule?.is_active ? rule.amount : 0}
        />
      </div>

      <Card>
        <CardHeader icon={Radio} kicker={`${history.length} declassified`} title="Previous drops" />
        <div className="p-4 sm:p-5">
          {history.length ? <DropHistory drops={history} viewedIds={viewedIds} /> : <EmptyState icon={PackageX} title="Archive empty" />}
        </div>
      </Card>
    </div>
  );
}
