"use client";

import { motion } from "framer-motion";
import { BadgeCheck, History, PencilLine, Shield, SkipForward, Swords } from "lucide-react";
import { useActionState, useEffect, useState, useTransition } from "react";
import { changeCheckin, submitCheckin } from "@/app/actions/game";
import { useLive } from "@/components/shell/LiveProvider";
import { Form, FormMessage, SubmitButton } from "@/components/ui/client";
import { Badge, Button, Card, CardHeader, Label, Select, Textarea } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";
import { formatDateTime, RESPONSES } from "@/lib/game";
import type { ActionResult, CheckinAudit, CheckinResponse, DailyCheckin, RpcSummary } from "@/lib/types";

const OPTIONS: { value: CheckinResponse; icon: typeof Shield; tone: "neon" | "alert" }[] = [
  { value: "completed", icon: BadgeCheck, tone: "neon" },
  { value: "standing", icon: Swords, tone: "neon" },
  { value: "skip", icon: SkipForward, tone: "alert" },
];

export function CheckinPanel({
  checkin,
  audit,
  locked,
  lockedReason,
  timezone,
  pointsPerCheckin,
}: {
  checkin: DailyCheckin | null;
  audit: CheckinAudit[];
  locked: boolean;
  lockedReason?: string;
  timezone: string;
  pointsPerCheckin: number;
}) {
  const { celebrate } = useLive();
  const [selected, setSelected] = useState<CheckinResponse | null>(null);
  const [pending, start] = useTransition();
  const [result, setResult] = useState<ActionResult<RpcSummary> | null>(null);
  const [amending, setAmending] = useState(false);
  const [amendState, amendAction, amendBusy] = useActionState<ActionResult<RpcSummary> | null, FormData>(changeCheckin, null);

  useEffect(() => {
    if (amendState?.ok) celebrate(amendState.data);
  }, [amendState, celebrate]);

  const confirm = () => {
    if (!selected) return;
    start(async () => {
      const res = await submitCheckin(selected);
      setResult(res);
      if (res.ok) {
        celebrate(res.data);
        setSelected(null);
      }
    });
  };

  if (checkin) {
    const meta = RESPONSES[checkin.response];
    const changesLeft = Math.max(0, 3 - checkin.revision);
    return (
      <Card glow={meta.success ? "neon" : "alert"}>
        <CardHeader icon={Shield} kicker="Field report filed" title="Today's check-in" />
        <div className="space-y-4 p-4 sm:p-5">
          <motion.div initial={{ scale: 0.95, opacity: 0 }} animate={{ scale: 1, opacity: 1 }} className="flex items-center gap-4">
            <span className={cn("grid size-14 place-items-center rounded-2xl border", meta.success ? "border-neon/50 bg-neon-deep text-neon" : "border-alert/50 bg-alert-deep text-alert")}>
              {meta.success ? <BadgeCheck className="size-7" aria-hidden /> : <SkipForward className="size-7" aria-hidden />}
            </span>
            <div>
              <p className={cn("text-lg font-bold uppercase tracking-[0.1em]", meta.success ? "text-neon" : "text-alert")}>{meta.label}</p>
              <p className="font-mono text-xs text-dim">
                Submitted {formatDateTime(checkin.created_at, timezone)}
                {checkin.revision > 1 && ` · amended ${checkin.revision - 1}×`}
              </p>
            </div>
          </motion.div>
          <FormMessage state={result} />

          {!amending ? (
            <Button variant="ghost" size="sm" onClick={() => setAmending(true)} disabled={changesLeft === 0 || locked}>
              <PencilLine className="size-3.5" aria-hidden />
              {changesLeft === 0 ? "Record sealed" : `Amend report (${changesLeft} left)`}
            </Button>
          ) : (
            <Form action={amendAction} busy={amendBusy} state={amendState} className="space-y-3 rounded-xl border border-line bg-base/60 p-4">
              <p className="text-xs text-dim">Amendments are permanently written to the audit log, visible to both operatives.</p>
              <div>
                <Label htmlFor="amend-response">New report</Label>
                <Select id="amend-response" name="response" defaultValue={checkin.response === "skip" ? "standing" : "skip"}>
                  {OPTIONS.filter((o) => o.value !== checkin.response).map((o) => (
                    <option key={o.value} value={o.value}>
                      {RESPONSES[o.value].label}
                    </option>
                  ))}
                </Select>
              </div>
              <div>
                <Label htmlFor="amend-reason">Reason for the record</Label>
                <Textarea id="amend-reason" name="reason" required minLength={3} maxLength={200} placeholder="Fat-fingered the wrong button…" className="min-h-16" />
              </div>
              <FormMessage state={amendState} />
              <div className="flex gap-2">
                <SubmitButton size="sm">File amendment</SubmitButton>
                <Button type="button" variant="ghost" size="sm" onClick={() => setAmending(false)}>
                  Cancel
                </Button>
              </div>
            </Form>
          )}

          {audit.length > 0 && (
            <div>
              <p className="mb-2 flex items-center gap-2 font-mono text-[10px] uppercase tracking-[0.2em] text-faint">
                <History className="size-3" aria-hidden /> Audit trail
              </p>
              <ol className="space-y-1.5 border-l border-line pl-3">
                {audit.map((a) => (
                  <li key={a.id} className="text-xs text-dim">
                    <span className="font-mono text-faint">{formatDateTime(a.changed_at, timezone)}</span> ·{" "}
                    {a.old_response ? (
                      <>
                        {RESPONSES[a.old_response].short} → <span className="text-ink">{RESPONSES[a.new_response].short}</span>
                        {a.reason && <> — “{a.reason}”</>}
                      </>
                    ) : (
                      <>
                        Filed <span className="text-ink">{RESPONSES[a.new_response].short}</span>
                      </>
                    )}
                  </li>
                ))}
              </ol>
            </div>
          )}
        </div>
      </Card>
    );
  }

  return (
    <Card>
      <CardHeader icon={Shield} kicker={`+${pointsPerCheckin} pts for a successful report`} title="Report in" />
      <div className="space-y-3 p-4 sm:p-5">
        {locked && (
          <p className="rounded-xl border border-amber/30 bg-amber/5 px-3 py-2 font-mono text-xs text-amber">{lockedReason}</p>
        )}
        <div className="grid gap-2 sm:grid-cols-3">
          {OPTIONS.map((o) => {
            const meta = RESPONSES[o.value];
            const active = selected === o.value;
            return (
              <button
                key={o.value}
                type="button"
                disabled={locked || pending}
                onClick={() => setSelected(active ? null : o.value)}
                aria-pressed={active}
                className={cn(
                  "flex min-h-24 flex-col items-start gap-2 rounded-xl border p-4 text-left transition active:scale-[0.98] disabled:opacity-40",
                  active
                    ? o.tone === "neon"
                      ? "border-neon bg-neon/10 glow-neon"
                      : "border-alert bg-alert/10 glow-alert"
                    : "border-line-strong bg-base/60 hover:border-neon/40",
                )}
              >
                <o.icon className={cn("size-5", o.tone === "neon" ? "text-neon" : "text-alert")} aria-hidden />
                <span className="text-sm font-bold uppercase tracking-[0.1em]">{meta.label}</span>
                <span className="text-xs text-dim">{meta.blurb}</span>
              </button>
            );
          })}
        </div>
        <FormMessage state={result} />
        <div className="flex flex-wrap items-center gap-3">
          <Button variant={selected === "skip" ? "danger" : "primary"} size="lg" disabled={!selected || pending || locked} onClick={confirm} className="w-full sm:w-auto">
            {pending ? "Transmitting…" : selected ? `Confirm: ${RESPONSES[selected].short}` : "Select a report"}
          </Button>
          <Badge>One report per day · amendments are audited</Badge>
        </div>
      </div>
    </Card>
  );
}
