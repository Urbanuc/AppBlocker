import { Activity, Hourglass, Users } from "lucide-react";
import { ProgressBar } from "@/components/ui/client";
import { Card } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";
import { pad2, type ChallengeProgress } from "@/lib/game";

export function StatusCard({
  name,
  progress,
  survival,
  message,
}: {
  name: string;
  progress: ChallengeProgress;
  survival: number;
  message: string;
}) {
  const live = progress.phase === "active" && !progress.isPaused;
  const dayDisplay = progress.phase === "pre" ? "00" : pad2(progress.day);
  return (
    <Card glow={live ? "neon" : undefined} className="brackets overflow-hidden">
      <div className="bg-grid-fine pointer-events-none absolute inset-0 opacity-60" aria-hidden />
      <div className="relative grid gap-6 p-5 sm:p-6 md:grid-cols-[1.4fr_1fr] md:items-end">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <span
              className={cn(
                "inline-flex items-center gap-2 rounded-md border px-2 py-1 font-mono text-[10px] font-bold uppercase tracking-[0.25em]",
                live ? "border-neon/40 bg-neon/10 text-neon" : progress.isPaused ? "border-alert/40 bg-alert/10 text-alert" : "border-line-strong text-dim",
              )}
            >
              <span className={cn("size-1.5 rounded-full", live ? "animate-pulse bg-neon" : "bg-current")} />
              {progress.isPaused ? "Paused" : progress.phase === "pre" ? "Standby" : progress.phase === "ended" ? "Concluded" : "Live"}
            </span>
            <span className="font-mono text-[10px] uppercase tracking-[0.25em] text-faint">Classified · Eyes only</span>
          </div>
          <h1 className="mt-4 text-2xl font-bold uppercase tracking-[0.14em] sm:text-3xl">{name}</h1>
          <div className="mt-3 flex items-end gap-3">
            <p className="font-mono text-6xl font-bold leading-none tracking-tight text-glow text-neon sm:text-7xl">
              <span className="sr-only">Day </span>
              {dayDisplay}
            </p>
            <p className="pb-1.5 font-mono text-lg text-dim">/ {progress.totalDays}</p>
          </div>
          <p className="mt-4 font-mono text-sm font-bold uppercase tracking-[0.12em] text-ink">
            <span className="text-neon">&gt; </span>
            {message}
            <span className="ml-1 inline-block h-4 w-2 translate-y-0.5 animate-blink bg-neon" aria-hidden />
          </p>
        </div>

        <div className="space-y-4">
          <div className="grid grid-cols-3 gap-2">
            <Metric icon={Hourglass} label={progress.phase === "pre" ? "Starts in" : "Remaining"} value={pad2(progress.phase === "pre" ? progress.daysUntilStart : progress.daysRemaining)} unit="days" />
            <Metric icon={Activity} label="Elapsed" value={`${progress.percentElapsed}`} unit="%" />
            <Metric icon={Users} label="Survival" value={`${survival}`} unit="%" alert={survival < 60} />
          </div>
          <div>
            <div className="mb-1.5 flex justify-between font-mono text-[10px] uppercase tracking-[0.2em] text-faint">
              <span>Operation progress</span>
              <span>{progress.percentElapsed}%</span>
            </div>
            <ProgressBar value={progress.percentElapsed} label="Operation progress" />
          </div>
          <div>
            <div className="mb-1.5 flex justify-between font-mono text-[10px] uppercase tracking-[0.2em] text-faint">
              <span>Group survival</span>
              <span>{survival}%</span>
            </div>
            <ProgressBar value={survival} tone={survival < 60 ? "alert" : "neon"} label="Group survival" />
          </div>
        </div>
      </div>
    </Card>
  );
}

function Metric({ icon: Icon, label, value, unit, alert }: { icon: typeof Activity; label: string; value: string; unit: string; alert?: boolean }) {
  return (
    <div className="rounded-xl border border-line bg-base/70 px-3 py-2.5">
      <p className="flex items-center gap-1.5 font-mono text-[9px] uppercase tracking-[0.18em] text-faint">
        <Icon className="size-3" aria-hidden />
        {label}
      </p>
      <p className={cn("mt-1 font-mono text-xl font-bold tabular-nums", alert ? "text-alert" : "text-ink")}>
        {value}
        <span className="ml-0.5 text-[10px] font-normal text-faint">{unit}</span>
      </p>
    </div>
  );
}
