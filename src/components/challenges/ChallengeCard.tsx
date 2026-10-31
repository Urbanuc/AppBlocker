"use client";

import { CheckCircle2, Circle, Send } from "lucide-react";
import { useActionState, useEffect } from "react";
import { completeChallenge } from "@/app/actions/game";
import { useLive } from "@/components/shell/LiveProvider";
import { Form, FormMessage, SubmitButton } from "@/components/ui/client";
import { Badge, Card, Textarea } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";
import { formatDate } from "@/lib/game";
import type { ActionResult, RpcSummary } from "@/lib/types";

export interface ChallengeView {
  id: string;
  title: string;
  description: string;
  date: string;
  image: string | null;
  isToday: boolean;
  completions: { userId: string; username: string; response: string; at: string }[];
}

export function ChallengeCard({ challenge, meId, points }: { challenge: ChallengeView; meId: string; points: number }) {
  const { celebrate } = useLive();
  const [state, action, busy] = useActionState<ActionResult<RpcSummary> | null, FormData>(completeChallenge, null);
  useEffect(() => {
    if (state?.ok) celebrate(state.data);
  }, [state, celebrate]);

  const mine = challenge.completions.find((c) => c.userId === meId);
  return (
    <Card glow={challenge.isToday && !mine ? "neon" : undefined} className="overflow-hidden">
      {challenge.image && (
        // eslint-disable-next-line @next/next/no-img-element
        <img src={challenge.image} alt="" className="max-h-72 w-full bg-base object-cover" />
      )}
      <div className="space-y-3 p-4 sm:p-5">
        <div className="flex flex-wrap items-center gap-2">
          <Badge tone={challenge.isToday ? "neon" : "muted"}>{challenge.isToday ? "Today" : formatDate(challenge.date)}</Badge>
          {points > 0 && <Badge>+{points} pts</Badge>}
          {mine && (
            <Badge tone="ok" dot>
              Completed
            </Badge>
          )}
        </div>
        <h3 className="text-lg font-bold uppercase tracking-[0.06em]">{challenge.title}</h3>
        {challenge.description && <p className="whitespace-pre-line text-sm text-dim">{challenge.description}</p>}

        {challenge.completions.length > 0 && (
          <ul className="space-y-2">
            {challenge.completions.map((c) => (
              <li key={c.userId} className="rounded-xl border border-line bg-base/60 px-3 py-2">
                <p className="flex items-center gap-2 font-mono text-[10px] uppercase tracking-[0.15em] text-neon">
                  <CheckCircle2 className="size-3" aria-hidden />
                  {c.username} · {c.at}
                </p>
                {c.response && <p className="mt-1 text-sm">{c.response}</p>}
              </li>
            ))}
          </ul>
        )}

        {challenge.isToday && !mine && (
          <Form action={action} busy={busy} state={state} className="space-y-2">
            <input type="hidden" name="challenge_id" value={challenge.id} />
            <Textarea name="response" maxLength={280} placeholder="Your submission, status update or prediction (optional, 280 chars)…" className="min-h-20" />
            <FormMessage state={state} />
            <SubmitButton size="md">
              <Send className="size-4" aria-hidden /> Mark complete
            </SubmitButton>
          </Form>
        )}
        {!challenge.isToday && !mine && (
          <p className={cn("flex items-center gap-2 font-mono text-[11px] uppercase tracking-[0.15em] text-faint")}>
            <Circle className="size-3" aria-hidden /> Expired — not completed
          </p>
        )}
      </div>
    </Card>
  );
}
