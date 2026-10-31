"use client";

import { X } from "lucide-react";
import { useMemo, useRef, useState } from "react";
import { cn } from "@/lib/cn";
import { formatDate } from "@/lib/game";
import type { CheckinResponse } from "@/lib/types";

/**
 * Series colours follow the entity (operative order), never rank, and were
 * validated for CVD separation + contrast against the panel surface (#0d1110).
 */
export const SERIES_COLORS = ["#1fa85c", "#9085e9"];

export interface SeriesPlayer {
  id: string;
  username: string;
}

/* ------------------------------------------------------------------ participation grid */

export function ParticipationGrid({
  players,
  days,
  cells,
  today,
}: {
  players: SeriesPlayer[];
  days: string[];
  cells: Record<string, CheckinResponse | undefined>; // key `${userId}:${date}`
  today: string;
}) {
  const [hover, setHover] = useState<{ player: string; date: string } | null>(null);
  const label = (r: CheckinResponse | undefined, date: string) =>
    r === "completed" ? "Completed" : r === "standing" ? "Still standing" : r === "skip" ? "Skipped" : date > today ? "Upcoming" : "No report";

  return (
    <div>
      <div className="overflow-x-auto pb-2">
        <div className="inline-grid min-w-full gap-y-2" style={{ gridTemplateColumns: `6.5rem repeat(${days.length}, minmax(14px, 1fr))` }}>
          {players.map((p, pi) => (
            <div key={p.id} className="contents">
              <div className="flex items-center gap-2 pr-2 font-mono text-[11px] uppercase text-dim">
                <span className="size-2 shrink-0 rounded-sm" style={{ background: SERIES_COLORS[pi] }} aria-hidden />
                <span className="truncate">{p.username}</span>
              </div>
              {days.map((d) => {
                const r = cells[`${p.id}:${d}`];
                const success = r === "completed" || r === "standing";
                const active = hover?.player === p.id && hover.date === d;
                return (
                  <button
                    key={d}
                    type="button"
                    onMouseEnter={() => setHover({ player: p.id, date: d })}
                    onFocus={() => setHover({ player: p.id, date: d })}
                    onMouseLeave={() => setHover(null)}
                    onClick={() => setHover({ player: p.id, date: d })}
                    aria-label={`${p.username}, ${formatDate(d)}: ${label(r, d)}`}
                    className="group grid h-7 place-items-center px-px"
                  >
                    <span
                      className={cn(
                        "grid size-full place-items-center rounded-[4px] border transition",
                        success && "border-transparent",
                        r === "skip" && "border-line-strong bg-base",
                        !r && (d > today ? "border-line/50 bg-transparent" : "border-line bg-base/40"),
                        d === today && "outline outline-1 outline-offset-1 outline-dim",
                        active && "ring-2 ring-ink/60",
                      )}
                      style={success ? { background: SERIES_COLORS[pi], opacity: r === "standing" ? 0.75 : 1 } : undefined}
                    >
                      {r === "skip" && <X className="size-3 text-dim" aria-hidden />}
                    </span>
                  </button>
                );
              })}
            </div>
          ))}
          <div />
          {days.map((d, i) => (
            <div key={d} className="pt-1 text-center font-mono text-[9px] text-faint">
              {i === 0 || (i + 1) % 5 === 0 ? i + 1 : ""}
            </div>
          ))}
        </div>
      </div>
      <div className="mt-2 flex min-h-5 flex-wrap items-center gap-x-4 gap-y-1 font-mono text-[10px] uppercase tracking-wider text-faint">
        {hover ? (
          <span className="text-ink">
            {players.find((p) => p.id === hover.player)?.username} · {formatDate(hover.date)} · {label(cells[`${hover.player}:${hover.date}`], hover.date)}
          </span>
        ) : (
          <>
            <span className="flex items-center gap-1.5">
              <span className="size-2.5 rounded-sm bg-dim" /> Completed
            </span>
            <span className="flex items-center gap-1.5">
              <span className="size-2.5 rounded-sm bg-dim opacity-75" /> Still standing
            </span>
            <span className="flex items-center gap-1.5">
              <X className="size-3" /> Skipped
            </span>
            <span className="flex items-center gap-1.5">
              <span className="size-2.5 rounded-sm border border-line" /> No report
            </span>
          </>
        )}
      </div>
    </div>
  );
}

/* ------------------------------------------------------------------ point progression */

export function PointsChart({
  players,
  days,
  series,
}: {
  players: SeriesPlayer[];
  days: string[];
  series: Record<string, number[]>; // cumulative points per day, aligned with days
}) {
  const ref = useRef<SVGSVGElement>(null);
  const [idx, setIdx] = useState<number | null>(null);
  const W = 640;
  const H = 240;
  const pad = { l: 36, r: 76, t: 12, b: 26 };
  const iw = W - pad.l - pad.r;
  const ih = H - pad.t - pad.b;

  const { max, min, ticks } = useMemo(() => {
    const values = Object.values(series).flat();
    const rawMax = Math.max(10, ...values);
    const rawMin = Math.min(0, ...values);
    const step = Math.pow(10, Math.floor(Math.log10(rawMax - rawMin || 10)));
    const nice = [1, 2, 2.5, 5, 10].map((m) => m * step).find((s) => (rawMax - rawMin) / s <= 5) ?? step * 10;
    const hi = Math.ceil(rawMax / nice) * nice;
    const lo = Math.floor(rawMin / nice) * nice;
    const t: number[] = [];
    for (let v = lo; v <= hi + 1e-9; v += nice) t.push(Math.round(v));
    return { max: hi, min: lo, ticks: t };
  }, [series]);

  const x = (i: number) => pad.l + (days.length <= 1 ? iw / 2 : (i / (days.length - 1)) * iw);
  const y = (v: number) => pad.t + ih - ((v - min) / (max - min || 1)) * ih;

  const onMove = (e: React.PointerEvent) => {
    const svg = ref.current;
    if (!svg || days.length === 0) return;
    const rect = svg.getBoundingClientRect();
    const px = ((e.clientX - rect.left) / rect.width) * W;
    const i = Math.round(((px - pad.l) / iw) * (days.length - 1));
    setIdx(Math.max(0, Math.min(days.length - 1, i)));
  };

  if (days.length === 0) return <p className="py-10 text-center font-mono text-xs uppercase tracking-[0.2em] text-faint">No data yet</p>;

  return (
    <div className="relative">
      <div className="mb-3 flex flex-wrap gap-4 font-mono text-[11px] uppercase tracking-wider text-dim" aria-hidden>
        {players.map((p, i) => (
          <span key={p.id} className="flex items-center gap-2">
            <span className="h-0.5 w-4 rounded-full" style={{ background: SERIES_COLORS[i] }} />
            {p.username}
          </span>
        ))}
      </div>
      <svg
        ref={ref}
        viewBox={`0 0 ${W} ${H}`}
        className="w-full touch-none select-none"
        role="img"
        aria-label="Cumulative points per operative by challenge day"
        onPointerMove={onMove}
        onPointerDown={onMove}
        onPointerLeave={() => setIdx(null)}
      >
        {ticks.map((t) => (
          <g key={t}>
            <line x1={pad.l} x2={W - pad.r} y1={y(t)} y2={y(t)} stroke="#1c2522" strokeWidth={1} />
            <text x={pad.l - 8} y={y(t)} dy="0.32em" textAnchor="end" className="fill-faint font-mono text-[10px]">
              {t}
            </text>
          </g>
        ))}
        {days.map((d, i) =>
          i === 0 || (i + 1) % 5 === 0 || i === days.length - 1 ? (
            <text key={d} x={x(i)} y={H - 6} textAnchor="middle" className="fill-faint font-mono text-[10px]">
              {i + 1}
            </text>
          ) : null,
        )}
        {players.map((p, pi) => {
          const vals = series[p.id] ?? [];
          if (!vals.length) return null;
          const d = vals.map((v, i) => `${i === 0 ? "M" : "L"}${x(i).toFixed(1)},${y(v).toFixed(1)}`).join(" ");
          const last = vals.length - 1;
          return (
            <g key={p.id}>
              <path d={d} fill="none" stroke={SERIES_COLORS[pi]} strokeWidth={2} strokeLinejoin="round" strokeLinecap="round" />
              <circle cx={x(last)} cy={y(vals[last])} r={4} fill={SERIES_COLORS[pi]} stroke="#0d1110" strokeWidth={2} />
              <text x={x(last) + 8} y={y(vals[last])} dy="0.32em" className="fill-dim font-mono text-[11px]">
                {p.username.slice(0, 9)} {vals[last]}
              </text>
            </g>
          );
        })}
        {idx !== null && (
          <g pointerEvents="none">
            <line x1={x(idx)} x2={x(idx)} y1={pad.t} y2={pad.t + ih} stroke="#8a9a93" strokeWidth={1} strokeDasharray="3 3" />
            {players.map((p, pi) => {
              const v = series[p.id]?.[idx];
              return v === undefined ? null : <circle key={p.id} cx={x(idx)} cy={y(v)} r={4} fill={SERIES_COLORS[pi]} stroke="#0d1110" strokeWidth={2} />;
            })}
          </g>
        )}
      </svg>
      {idx !== null && (
        <div
          className="pointer-events-none absolute top-8 rounded-lg border border-line-strong bg-panel-2/95 px-3 py-2 font-mono text-[11px] shadow-xl"
          style={{ left: `${(x(idx) / W) * 100}%`, transform: `translateX(${idx > days.length / 2 ? "-110%" : "10%"})` }}
        >
          <p className="text-faint">
            DAY {idx + 1} · {formatDate(days[idx], { day: "2-digit", month: "short" })}
          </p>
          {players.map((p, pi) => (
            <p key={p.id} className="flex items-center gap-2 text-ink">
              <span className="size-2 rounded-sm" style={{ background: SERIES_COLORS[pi] }} />
              {p.username}: <span className="font-bold">{series[p.id]?.[idx] ?? 0}</span>
            </p>
          ))}
        </div>
      )}
      <details className="mt-3">
        <summary className="cursor-pointer font-mono text-[10px] uppercase tracking-[0.2em] text-faint hover:text-ink">View as table</summary>
        <div className="mt-2 max-h-64 overflow-auto">
          <table className="w-full font-mono text-xs">
            <thead>
              <tr className="text-left text-faint">
                <th className="py-1 pr-3 font-normal">Day</th>
                {players.map((p) => (
                  <th key={p.id} className="py-1 pr-3 text-right font-normal">
                    {p.username}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {days.map((d, i) => (
                <tr key={d} className="border-t border-line">
                  <td className="py-1 pr-3 text-dim">
                    {i + 1} · {formatDate(d, { day: "2-digit", month: "short" })}
                  </td>
                  {players.map((p) => (
                    <td key={p.id} className="py-1 pr-3 text-right tabular-nums">
                      {series[p.id]?.[i] ?? 0}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </div>
  );
}
