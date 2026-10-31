"use client";

import { motion } from "framer-motion";
import { Lock } from "lucide-react";
import { useState } from "react";
import { AchievementIcon } from "@/components/icons";
import { Badge } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";

export interface AchievementView {
  id: string;
  name: string;
  description: string;
  icon: string;
  points_reward: number;
  condition: string;
  unlockedAt: string | null;
  otherUnlocked: boolean;
  progress: { current: number; target: number } | null;
}

export function AchievementGrid({ items, otherName }: { items: AchievementView[]; otherName: string | null }) {
  const [filter, setFilter] = useState<"all" | "unlocked" | "locked">("all");
  const shown = items.filter((a) => (filter === "all" ? true : filter === "unlocked" ? a.unlockedAt : !a.unlockedAt));

  return (
    <div>
      <div className="mb-4 inline-flex rounded-xl border border-line bg-panel p-1" role="tablist" aria-label="Filter achievements">
        {(["all", "unlocked", "locked"] as const).map((f) => (
          <button
            key={f}
            role="tab"
            aria-selected={filter === f}
            onClick={() => setFilter(f)}
            className={cn(
              "rounded-lg px-3 py-1.5 font-mono text-[11px] uppercase tracking-[0.15em] transition",
              filter === f ? "bg-neon/10 text-neon" : "text-faint hover:text-ink",
            )}
          >
            {f}
          </button>
        ))}
      </div>
      <ul className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
        {shown.map((a, i) => {
          const unlocked = Boolean(a.unlockedAt);
          const pct = a.progress ? Math.round((a.progress.current / Math.max(1, a.progress.target)) * 100) : 0;
          return (
            <motion.li
              key={a.id}
              layout
              initial={{ opacity: 0, y: 10 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ delay: i * 0.03 }}
              className={cn(
                "relative flex gap-4 overflow-hidden rounded-2xl border p-4 transition",
                unlocked ? "border-neon/40 bg-panel glow-neon" : "border-line bg-panel/60",
              )}
            >
              <span
                className={cn(
                  "relative grid size-14 shrink-0 place-items-center rounded-2xl border",
                  unlocked ? "border-neon/50 bg-neon-deep text-neon" : "border-line-strong bg-base text-faint grayscale",
                )}
              >
                <AchievementIcon name={a.icon} className="size-6" />
                {!unlocked && (
                  <span className="absolute -bottom-1.5 -right-1.5 grid size-6 place-items-center rounded-lg border border-line-strong bg-panel-2">
                    <Lock className="size-3 text-dim" aria-label="Locked" />
                  </span>
                )}
              </span>
              <div className="min-w-0 flex-1">
                <div className="flex items-start justify-between gap-2">
                  <h3 className={cn("font-bold uppercase tracking-[0.08em]", unlocked ? "text-ink" : "text-dim")}>{a.name}</h3>
                  {a.points_reward > 0 && <span className={cn("shrink-0 font-mono text-xs font-bold", unlocked ? "text-neon" : "text-faint")}>+{a.points_reward}</span>}
                </div>
                <p className="mt-0.5 text-sm text-dim">{a.description}</p>
                <p className="mt-1 font-mono text-[10px] uppercase tracking-[0.15em] text-faint">Condition · {a.condition}</p>
                {unlocked ? (
                  <p className="mt-2 font-mono text-[10px] uppercase tracking-[0.15em] text-neon">Unlocked {a.unlockedAt}</p>
                ) : (
                  a.progress && (
                    <div className="mt-2">
                      <div className="h-1.5 overflow-hidden rounded-full bg-line">
                        <motion.div className="h-full rounded-full bg-dim" initial={{ width: 0 }} animate={{ width: `${pct}%` }} transition={{ duration: 0.8 }} />
                      </div>
                      <p className="mt-1 font-mono text-[10px] text-faint">
                        {a.progress.current} / {a.progress.target}
                      </p>
                    </div>
                  )
                )}
                {otherName && a.otherUnlocked && (
                  <Badge className="mt-2" tone={unlocked ? "muted" : "warn"}>
                    {otherName} has it
                  </Badge>
                )}
              </div>
            </motion.li>
          );
        })}
      </ul>
    </div>
  );
}
