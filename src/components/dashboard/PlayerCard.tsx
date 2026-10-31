"use client";

import { motion } from "framer-motion";
import { Award, CalendarCheck, Flame, Star } from "lucide-react";
import { useLive } from "@/components/shell/LiveProvider";
import { Avatar, Badge, Card, StatusDot } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";
import { relativeTime, type LeaderboardEntry, type Tone } from "@/lib/game";

export function PlayerCard({
  player,
  isMe,
  status,
  index = 0,
}: {
  player: LeaderboardEntry;
  isMe: boolean;
  status: { label: string; tone: Tone };
  index?: number;
}) {
  const { online } = useLive();
  const on = online.has(player.id);
  return (
    <motion.div initial={{ opacity: 0, y: 14 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.08 * index, duration: 0.4 }}>
      <Card glow={isMe ? "neon" : undefined} className={cn("h-full overflow-hidden", isMe && "brackets")}>
        <div className="flex items-start gap-4 p-4 sm:p-5">
          <div className="relative">
            <Avatar name={player.username} src={player.avatar_signed} size="lg" me={isMe} />
            <span className="absolute -bottom-1 -right-1 grid size-4 place-items-center rounded-full border-2 border-panel bg-panel">
              <StatusDot tone={on ? "ok" : "muted"} pulse={on} />
            </span>
          </div>
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-center gap-2">
              <h3 className="truncate text-lg font-bold">{player.username}</h3>
              {isMe && <Badge tone="neon">You</Badge>}
              {player.role === "admin" && <Badge>Command</Badge>}
            </div>
            <p className="mt-0.5 font-mono text-[11px] uppercase tracking-[0.18em] text-dim">
              {player.player_title} · {player.tier}
            </p>
            <div className="mt-2 flex flex-wrap items-center gap-2">
              <Badge tone={status.tone} dot>
                {status.label}
              </Badge>
              <span className="font-mono text-[10px] uppercase tracking-wider text-faint">{on ? "Online now" : `Seen ${relativeTime(player.last_seen_at)}`}</span>
            </div>
          </div>
          <div className="text-right">
            <p className="font-mono text-[10px] uppercase tracking-[0.2em] text-faint">Rank</p>
            <p className={cn("font-mono text-3xl font-bold", player.position === 1 ? "text-neon text-glow" : "text-dim")}>#{player.position}</p>
          </div>
        </div>
        <div className="grid grid-cols-4 border-t border-line">
          <Cell icon={Star} label="Points" value={player.total_points} accent />
          <Cell icon={Flame} label="Streak" value={player.current_streak} />
          <Cell icon={CalendarCheck} label="Days" value={player.successful_checkins} />
          <Cell icon={Award} label="Badges" value={player.achievements_count} />
        </div>
      </Card>
    </motion.div>
  );
}

function Cell({ icon: Icon, label, value, accent }: { icon: typeof Star; label: string; value: number; accent?: boolean }) {
  return (
    <div className="border-r border-line px-2 py-3 text-center last:border-r-0">
      <p className="flex items-center justify-center gap-1 font-mono text-[9px] uppercase tracking-[0.15em] text-faint">
        <Icon className="size-3" aria-hidden />
        {label}
      </p>
      <p className={cn("mt-1 font-mono text-xl font-bold tabular-nums", accent ? "text-neon" : "text-ink")}>{value}</p>
    </div>
  );
}
