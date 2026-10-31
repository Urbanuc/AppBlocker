import { ShieldAlert } from "lucide-react";
import { redirect } from "next/navigation";
import { logout } from "@/app/actions/auth";
import { Header } from "@/components/shell/Header";
import { LiveProvider } from "@/components/shell/LiveProvider";
import { BottomNav, Sidebar, type NavPlayer } from "@/components/shell/Nav";
import { Button } from "@/components/ui/primitives";
import { getAppContext } from "@/lib/data";
import { isSupabaseConfigured } from "@/lib/env";
import { formatDate, pad2 } from "@/lib/game";

export default async function AppLayout({ children }: { children: React.ReactNode }) {
  if (!isSupabaseConfigured()) redirect("/setup");
  const ctx = await getAppContext();

  if (ctx.kind === "not_member") {
    return (
      <main className="grid min-h-dvh place-items-center px-6 text-center">
        <div className="max-w-sm">
          <ShieldAlert className="mx-auto size-10 text-alert" aria-hidden />
          <h1 className="mt-4 text-xl font-bold uppercase tracking-[0.12em]">Access denied</h1>
          <p className="mt-2 text-sm text-dim">This account is not one of the two authorized operatives.</p>
          <form action={logout} className="mt-6">
            <Button type="submit" variant="danger">Log out</Button>
          </form>
        </div>
      </main>
    );
  }

  const { count } = await ctx.supabase.from("notifications").select("id", { count: "exact", head: true }).eq("is_read", false);
  const unread = count ?? 0;
  const players: NavPlayer[] = ctx.players.map((p) => ({ id: p.id, username: p.username, avatar: p.avatar_signed ?? null, lastSeen: p.last_seen_at }));
  const me = players.find((p) => p.id === ctx.userId)!;
  const { progress } = ctx;
  const dayLabel =
    progress.phase === "pre" ? `T-${pad2(progress.daysUntilStart)}` : progress.phase === "ended" ? "COMPLETE" : `DAY ${pad2(progress.day)}/${progress.totalDays}`;

  return (
    <LiveProvider userId={ctx.userId} username={ctx.profile.username} initialUnlocks={ctx.sync.new_achievements}
      profileSignatures={Object.fromEntries(ctx.players.map((p) => [p.id, `${p.username}|${p.avatar_url}|${p.player_title}`]))}
    >
      <Sidebar isAdmin={ctx.isAdmin} players={players} unread={unread} />
      <div className="lg:pl-64">
        <Header me={me} players={players} dayLabel={dayLabel} dateLabel={formatDate(ctx.today, { weekday: "short", day: "2-digit", month: "short", year: "numeric" })} unread={unread} />
        <main className="mx-auto max-w-6xl px-4 pb-28 pt-6 sm:px-6 lg:pb-12">{children}</main>
      </div>
      <BottomNav />
    </LiveProvider>
  );
}
