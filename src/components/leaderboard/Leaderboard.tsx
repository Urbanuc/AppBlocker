"use client";

import { AnimatePresence, LayoutGroup, motion } from "framer-motion";
import { ChevronsUp, Crown, Flame, Medal } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { Avatar, Badge } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";
import type { LeaderboardEntry } from "@/lib/game";

/** Live leaderboard — rows animate to their new position when ranks change. */
export function Leaderboard({ entries, meId, compact }: { entries: LeaderboardEntry[]; meId: string; compact?: boolean }) {
  const order = entries.map((e) => e.id).join(",");
  const previous = useRef(order);
  const [flash, setFlash] = useState<string | null>(null);

  useEffect(() => {
    if (previous.current !== order) {
      const leader = entries[0]?.id ?? null;
      previous.current = order;
      const show = setTimeout(() => setFlash(leader), 0);
      const hide = setTimeout(() => setFlash(null), 2500);
      return () => {
        clearTimeout(show);
        clearTimeout(hide);
      };
    }
  }, [order, entries]);

  return (
    <LayoutGroup>
      <div role="table" aria-label="Leaderboard" className="divide-y divide-line">
        {!compact && (
          <div role="row" className="hidden grid-cols-[3rem_1fr_6rem_5rem_5rem_6rem] gap-3 px-5 py-2 font-mono text-[10px] uppercase tracking-[0.2em] text-faint sm:grid">
            <span role="columnheader">Pos</span>
            <span role="columnheader">Operative</span>
            <span role="columnheader" className="text-right">Points</span>
            <span role="columnheader" className="text-right">Streak</span>
            <span role="columnheader" className="text-right">Badges</span>
            <span role="columnheader" className="text-right">Diff</span>
          </div>
        )}
        {entries.map((e) => {
          const isMe = e.id === meId;
          return (
            <motion.div
              layout
              key={e.id}
              role="row"
              transition={{ type: "spring", stiffness: 350, damping: 32 }}
              className={cn(
                "relative grid grid-cols-[2.5rem_1fr_auto] items-center gap-3 px-4 py-3.5 sm:px-5",
                !compact && "sm:grid-cols-[3rem_1fr_6rem_5rem_5rem_6rem]",
                isMe && "bg-neon/[0.04]",
              )}
            >
              <AnimatePresence>
                {flash === e.id && (
                  <motion.span
                    className="pointer-events-none absolute inset-0 bg-neon/10"
                    initial={{ opacity: 1 }}
                    animate={{ opacity: 0 }}
                    exit={{ opacity: 0 }}
                    transition={{ duration: 2.2 }}
                  />
                )}
              </AnimatePresence>
              <span role="cell" className="flex items-center">
                <span
                  className={cn(
                    "grid size-9 place-items-center rounded-lg border font-mono text-sm font-bold",
                    e.position === 1 ? "border-neon/50 bg-neon/10 text-neon" : "border-line-strong bg-panel-2 text-dim",
                  )}
                >
                  {e.position === 1 ? <Crown className="size-4" aria-label="1" /> : e.position}
                </span>
              </span>
              <span role="cell" className="flex min-w-0 items-center gap-3">
                <Avatar name={e.username} src={e.avatar_signed} size="sm" me={isMe} />
                <span className="min-w-0">
                  <span className="flex items-center gap-2">
                    <span className="truncate font-semibold">{e.username}</span>
                    {isMe && <span className="font-mono text-[10px] text-neon">YOU</span>}
                  </span>
                  <Badge tone={e.label === "UNDER OBSERVATION" ? "danger" : e.position === 1 ? "neon" : "muted"} className="mt-1">
                    {e.label}
                  </Badge>
                </span>
              </span>
              <span role="cell" className="text-right">
                <motion.span key={e.total_points} initial={{ scale: 1.25, color: "#3dff8b" }} animate={{ scale: 1, color: "#e4ede8" }} className="block font-mono text-lg font-bold tabular-nums">
                  {e.total_points}
                </motion.span>
                <span className={cn("block font-mono text-[10px] uppercase text-faint", !compact && "sm:hidden")}>
                  {e.gap > 0 ? `-${e.gap} pts` : e.lead > 0 ? `+${e.lead} lead` : "pts"}
                </span>
              </span>
              {!compact && (
                <>
                  <span role="cell" className="hidden items-center justify-end gap-1 font-mono tabular-nums sm:flex">
                    <Flame className="size-3.5 text-amber" aria-hidden />
                    {e.current_streak}
                  </span>
                  <span role="cell" className="hidden items-center justify-end gap-1 font-mono tabular-nums sm:flex">
                    <Medal className="size-3.5 text-dim" aria-hidden />
                    {e.achievements_count}
                  </span>
                  <span role="cell" className="hidden text-right font-mono text-sm tabular-nums sm:block">
                    {e.gap > 0 ? (
                      <span className="text-alert">−{e.gap}</span>
                    ) : e.lead > 0 ? (
                      <span className="inline-flex items-center gap-1 text-neon">
                        <ChevronsUp className="size-3.5" aria-hidden />+{e.lead}
                      </span>
                    ) : (
                      <span className="text-faint">±0</span>
                    )}
                  </span>
                </>
              )}
            </motion.div>
          );
        })}
      </div>
    </LayoutGroup>
  );
}
