"use client";

import { Copy, Eye, EyeOff, ImagePlus, KeyRound, Pencil, RefreshCw, Trash2, Wand2, X } from "lucide-react";
import { useActionState, useEffect, useRef, useState, useTransition } from "react";
import {
  awardBonus,
  createChallenge,
  createDrop,
  createInvite,
  deleteAchievement,
  deleteChallenge,
  deleteDrop,
  grantAchievement,
  recalculateAll,
  saveAchievement,
  saveRule,
  saveSettings,
  setChallengePublished,
  setDropPublished,
  updateDrop,
} from "@/app/actions/admin";
import { ACHIEVEMENT_ICONS, AchievementIcon } from "@/components/icons";
import { useLive } from "@/components/shell/LiveProvider";
import { Form, FormMessage, SubmitButton } from "@/components/ui/client";
import { Badge, Button, Input, Label, Select, Textarea } from "@/components/ui/primitives";
import { cn } from "@/lib/cn";
import { CONDITION_LABELS, formatDate } from "@/lib/game";
import type { Achievement, ActionResult, ChallengeSettings, DailyChallenge, DailyDrop, PointRule } from "@/lib/types";
import { CONDITION_TYPES } from "@/lib/validation";

/* ---------------------------------------------------------------- shared */

function useAction() {
  const [pending, start] = useTransition();
  const { toast } = useLive();
  const run = (fn: () => Promise<ActionResult>, confirmText?: string) => {
    if (confirmText && !window.confirm(confirmText)) return;
    start(async () => {
      const r = await fn();
      toast({ title: r.ok ? "Done" : "Error", message: r.message, tone: r.ok ? "ok" : "danger" });
    });
  };
  return { pending, run };
}

function ImageField({ name = "image", existing }: { name?: string; existing?: string | null }) {
  const [preview, setPreview] = useState<string | null>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const shown = preview ?? existing ?? null;
  // clear the preview when the surrounding form is reset after a successful save
  useEffect(() => {
    const form = inputRef.current?.form;
    const onReset = () => setPreview(null);
    form?.addEventListener("reset", onReset);
    return () => form?.removeEventListener("reset", onReset);
  }, []);
  return (
    <div>
      <Label htmlFor={`${name}-${existing ?? "new"}`}>Image (PNG/JPG/WEBP/GIF, ≤ 5 MB)</Label>
      <label
        htmlFor={`${name}-${existing ?? "new"}`}
        className="flex cursor-pointer items-center gap-3 rounded-xl border border-dashed border-line-strong bg-base/60 p-3 transition hover:border-neon/50"
      >
        {shown ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={shown} alt="" className="size-16 rounded-lg object-cover" />
        ) : (
          <span className="grid size-16 place-items-center rounded-lg bg-panel-2 text-faint">
            <ImagePlus className="size-5" aria-hidden />
          </span>
        )}
        <span className="text-sm text-dim">{preview ? "Image selected — will upload on save" : existing ? "Tap to replace image" : "Tap to choose an image"}</span>
      </label>
      <input
        ref={inputRef}
        id={`${name}-${existing ?? "new"}`}
        type="file"
        name={name}
        accept="image/png,image/jpeg,image/webp,image/gif"
        className="sr-only"
        onChange={(e) => {
          const f = e.target.files?.[0];
          setPreview(f ? URL.createObjectURL(f) : null);
        }}
      />
    </div>
  );
}

function dropStatus(d: { is_published: boolean; publication_date: string }, today: string) {
  if (!d.is_published) return { label: "Draft", tone: "muted" as const };
  if (d.publication_date > today) return { label: "Scheduled", tone: "warn" as const };
  return { label: "Live", tone: "ok" as const };
}

/* ---------------------------------------------------------------- invites / recalc */

export function InvitePanel({ seatsLeft }: { seatsLeft: number }) {
  const [state, action, busy] = useActionState(createInvite, null);
  const [copied, setCopied] = useState(false);
  if (seatsLeft <= 0) return <p className="text-sm text-dim">Both seats are filled. Registration is permanently closed by the database.</p>;
  return (
    <Form action={action} busy={busy} state={state} className="space-y-3">
      <p className="text-sm text-dim">Generate a one-time invite for the second operative. Only the hash is stored — copy the code now.</p>
      {state?.ok && state.data && (
        <div className="flex items-center gap-2 rounded-xl border border-neon/40 bg-neon/5 p-3">
          <code className="flex-1 font-mono text-lg font-bold tracking-wider text-neon">{state.data}</code>
          <Button
            type="button"
            size="sm"
            variant="outline"
            onClick={async () => {
              await navigator.clipboard.writeText(state.data!);
              setCopied(true);
            }}
          >
            <Copy className="size-3.5" aria-hidden /> {copied ? "Copied" : "Copy"}
          </Button>
        </div>
      )}
      <FormMessage state={state} />
      <SubmitButton variant="outline" size="sm">
        <KeyRound className="size-3.5" aria-hidden /> Generate invite code
      </SubmitButton>
    </Form>
  );
}

export function RecalcButton() {
  const { pending, run } = useAction();
  return (
    <Button variant="outline" size="sm" disabled={pending} onClick={() => run(recalculateAll)}>
      <RefreshCw className={cn("size-3.5", pending && "animate-spin")} aria-hidden /> Reconcile ledgers
    </Button>
  );
}

/* ---------------------------------------------------------------- drops */

export function CreateDropForm({ today }: { today: string }) {
  const [state, action, busy] = useActionState(createDrop, null);
  return (
    <Form action={action} busy={busy} state={state} resetOnSuccess className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2">
        <div>
          <Label htmlFor="drop-title">Title</Label>
          <Input id="drop-title" name="title" required maxLength={80} placeholder="Monday Motivation" />
        </div>
        <div>
          <Label htmlFor="drop-date">Publication date</Label>
          <Input id="drop-date" name="publication_date" type="date" defaultValue={today} required />
        </div>
      </div>
      <div>
        <Label htmlFor="drop-caption">Caption</Label>
        <Textarea id="drop-caption" name="caption" maxLength={500} placeholder="A funny caption for today's meme…" />
      </div>
      <ImageField />
      <p className="text-xs text-faint">Keep it to memes and harmless content — this is a motivation feed, not a temptation feed.</p>
      <div>
        <Label htmlFor="drop-mode">Publishing</Label>
        <Select id="drop-mode" name="mode" defaultValue="publish">
          <option value="publish">Publish on its date</option>
          <option value="draft">Save as draft</option>
        </Select>
        <p className="mt-1.5 text-xs text-faint">Pick a future date to schedule it. Drafts stay hidden until you publish them.</p>
      </div>
      <FormMessage state={state} />
      <SubmitButton pendingText="UPLOADING…">Arm drop</SubmitButton>
    </Form>
  );
}

export function DropRow({ drop, today }: { drop: DailyDrop; today: string }) {
  const [editing, setEditing] = useState(false);
  const [state, action, busy] = useActionState(updateDrop, null);
  const { pending, run } = useAction();
  const status = dropStatus(drop, today);
  return (
    <li className="p-4 sm:p-5">
      <div className="flex items-start gap-4">
        {drop.image_signed ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={drop.image_signed} alt="" className="size-16 shrink-0 rounded-lg object-cover" />
        ) : (
          <span className="grid size-16 shrink-0 place-items-center rounded-lg bg-panel-2 text-faint">
            <ImagePlus className="size-5" aria-hidden />
          </span>
        )}
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <span className="font-mono text-xs text-dim">{formatDate(drop.publication_date)}</span>
            <Badge tone={status.tone} dot>
              {status.label}
            </Badge>
          </div>
          <p className="mt-1 truncate font-semibold">{drop.title}</p>
          {drop.caption && <p className="line-clamp-2 text-sm text-dim">{drop.caption}</p>}
        </div>
        <div className="flex shrink-0 flex-col gap-1 sm:flex-row">
          <Button size="sm" variant="ghost" onClick={() => setEditing((e) => !e)} aria-label="Edit drop">
            {editing ? <X className="size-3.5" /> : <Pencil className="size-3.5" />}
          </Button>
          <Button size="sm" variant="ghost" disabled={pending} onClick={() => run(() => setDropPublished(drop.id, !drop.is_published))} aria-label={drop.is_published ? "Unpublish" : "Publish"}>
            {drop.is_published ? <EyeOff className="size-3.5" /> : <Eye className="size-3.5" />}
          </Button>
          <Button size="sm" variant="ghost" disabled={pending} onClick={() => run(() => deleteDrop(drop.id), `Delete drop "${drop.title}"?`)} aria-label="Delete drop">
            <Trash2 className="size-3.5 text-alert" />
          </Button>
        </div>
      </div>
      {editing && (
        <Form action={action} busy={busy} state={state} className="mt-4 space-y-3 rounded-xl border border-line bg-base/60 p-4">
          <input type="hidden" name="id" value={drop.id} />
          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <Label htmlFor={`t-${drop.id}`}>Title</Label>
              <Input id={`t-${drop.id}`} name="title" defaultValue={drop.title} required maxLength={80} />
            </div>
            <div>
              <Label htmlFor={`d-${drop.id}`}>Publication date</Label>
              <Input id={`d-${drop.id}`} name="publication_date" type="date" defaultValue={drop.publication_date} required />
            </div>
          </div>
          <div>
            <Label htmlFor={`c-${drop.id}`}>Caption</Label>
            <Textarea id={`c-${drop.id}`} name="caption" defaultValue={drop.caption} maxLength={500} />
          </div>
          <ImageField existing={drop.image_signed ?? null} />
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" name="is_published" defaultChecked={drop.is_published} className="size-4 accent-[#3dff8b]" /> Published
          </label>
          <FormMessage state={state} />
          <SubmitButton size="sm">Save changes</SubmitButton>
        </Form>
      )}
    </li>
  );
}

/* ---------------------------------------------------------------- challenges */

const CHALLENGE_TEMPLATES = [
  { title: "Post your most ridiculous meme", description: "Describe or link the most absurd meme you can find. Judged by vibes only." },
  { title: "Send a motivational message", description: "Write a short, dramatic motivational message for the other operative." },
  { title: "Predict tomorrow's leader", description: "Who will have more points tomorrow, and by how much? Closest guess earns eternal bragging rights." },
  { title: "Touch grass", description: "Spend 20 minutes outside — a walk, a climb, a photo walk. Report what you saw." },
  { title: "Funny status update", description: "Submit your current status in the style of a military field report." },
  { title: "Cold shower protocol", description: "Survive a 60-second cold shower. Describe the experience in one sentence." },
  { title: "Take one good photo", description: "Take a photo of something interesting today and describe it in 10 words." },
  { title: "Fifty push-ups", description: "Complete 50 push-ups today, in as many sets as you need." },
];

export function CreateChallengeForm({ today }: { today: string }) {
  const [state, action, busy] = useActionState(createChallenge, null);
  const titleRef = useRef<HTMLInputElement>(null);
  const descRef = useRef<HTMLTextAreaElement>(null);
  return (
    <Form action={action} busy={busy} state={state} resetOnSuccess className="space-y-4">
      <div>
        <p className="mb-2 flex items-center gap-1.5 font-mono text-[10px] uppercase tracking-[0.2em] text-faint">
          <Wand2 className="size-3" aria-hidden /> Quick templates
        </p>
        <div className="flex flex-wrap gap-1.5">
          {CHALLENGE_TEMPLATES.map((t) => (
            <button
              key={t.title}
              type="button"
              onClick={() => {
                if (titleRef.current) titleRef.current.value = t.title;
                if (descRef.current) descRef.current.value = t.description;
              }}
              className="rounded-lg border border-line-strong bg-panel-2 px-2.5 py-1 text-xs text-dim transition hover:border-neon/40 hover:text-neon"
            >
              {t.title}
            </button>
          ))}
        </div>
      </div>
      <div className="grid gap-4 sm:grid-cols-[2fr_1fr]">
        <div>
          <Label htmlFor="ch-title">Title</Label>
          <Input ref={titleRef} id="ch-title" name="title" required maxLength={80} />
        </div>
        <div>
          <Label htmlFor="ch-date">Date</Label>
          <Input id="ch-date" name="challenge_date" type="date" defaultValue={today} required />
        </div>
      </div>
      <div>
        <Label htmlFor="ch-desc">Description</Label>
        <Textarea ref={descRef} id="ch-desc" name="description" maxLength={500} />
      </div>
      <ImageField />
      <div>
        <Label htmlFor="ch-mode">Publishing</Label>
        <Select id="ch-mode" name="mode" defaultValue="publish">
          <option value="publish">Publish (visible on its date)</option>
          <option value="draft">Draft</option>
        </Select>
      </div>
      <FormMessage state={state} />
      <SubmitButton>Issue challenge</SubmitButton>
    </Form>
  );
}

export function ChallengeRow({ challenge, today, completions }: { challenge: DailyChallenge; today: string; completions: number }) {
  const { pending, run } = useAction();
  const status = dropStatus({ is_published: challenge.is_published, publication_date: challenge.challenge_date }, today);
  return (
    <li className="flex items-start gap-3 p-4 sm:px-5">
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-2">
          <span className="font-mono text-xs text-dim">{formatDate(challenge.challenge_date)}</span>
          <Badge tone={status.tone} dot>
            {status.label}
          </Badge>
          <Badge>{completions}/2 done</Badge>
        </div>
        <p className="mt-1 font-semibold">{challenge.title}</p>
        {challenge.description && <p className="line-clamp-2 text-sm text-dim">{challenge.description}</p>}
      </div>
      <Button size="sm" variant="ghost" disabled={pending} onClick={() => run(() => setChallengePublished(challenge.id, !challenge.is_published))} aria-label={challenge.is_published ? "Unpublish" : "Publish"}>
        {challenge.is_published ? <EyeOff className="size-3.5" /> : <Eye className="size-3.5" />}
      </Button>
      <Button size="sm" variant="ghost" disabled={pending} onClick={() => run(() => deleteChallenge(challenge.id), `Delete "${challenge.title}"? Completions are removed too.`)} aria-label="Delete">
        <Trash2 className="size-3.5 text-alert" />
      </Button>
    </li>
  );
}

/* ---------------------------------------------------------------- points */

export function BonusForm({ players }: { players: { id: string; username: string }[] }) {
  const [state, action, busy] = useActionState(awardBonus, null);
  return (
    <Form action={action} busy={busy} state={state} resetOnSuccess className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2">
        <div>
          <Label htmlFor="bonus-user">Operative</Label>
          <Select id="bonus-user" name="user_id" required defaultValue="">
            <option value="" disabled>
              Select…
            </option>
            {players.map((p) => (
              <option key={p.id} value={p.id}>
                {p.username}
              </option>
            ))}
          </Select>
        </div>
        <div>
          <Label htmlFor="bonus-amount">Points (−500 … 500)</Label>
          <Input id="bonus-amount" name="amount" type="number" min={-500} max={500} step={1} required placeholder="25" />
        </div>
      </div>
      <div>
        <Label htmlFor="bonus-reason">Reason (recorded permanently)</Label>
        <Input id="bonus-reason" name="reason" required minLength={3} maxLength={160} placeholder="Best meme of the week" />
      </div>
      <FormMessage state={state} />
      <SubmitButton>Authorize</SubmitButton>
    </Form>
  );
}

export function RuleRow({ rule }: { rule: PointRule }) {
  const [state, action, busy] = useActionState(saveRule, null);
  return (
    <Form action={action} busy={busy} state={state} className="grid items-end gap-3 p-4 sm:grid-cols-[2fr_1fr_1fr_auto_auto] sm:px-5">
      <input type="hidden" name="key" value={rule.key} />
      <div>
        <Label htmlFor={`rl-${rule.key}`}>{rule.kind.replace("_", " ")}</Label>
        <Input id={`rl-${rule.key}`} name="label" defaultValue={rule.label} maxLength={60} required />
      </div>
      <div>
        <Label htmlFor={`ra-${rule.key}`}>Points</Label>
        <Input id={`ra-${rule.key}`} name="amount" type="number" min={0} max={1000} defaultValue={rule.amount} required />
      </div>
      <div>
        <Label htmlFor={`rt-${rule.key}`}>Days</Label>
        {rule.kind === "streak" ? (
          <Input id={`rt-${rule.key}`} name="threshold" type="number" min={1} max={92} defaultValue={rule.threshold ?? 7} required />
        ) : (
          <Input id={`rt-${rule.key}`} disabled placeholder="—" />
        )}
      </div>
      <label className="flex h-11 items-center gap-2 text-sm">
        <input type="checkbox" name="is_active" defaultChecked={rule.is_active} className="size-4 accent-[#3dff8b]" /> Active
      </label>
      <SubmitButton size="md" variant="outline">
        Save
      </SubmitButton>
      {state?.message && (
        <div className="sm:col-span-5">
          <FormMessage state={state} />
        </div>
      )}
    </Form>
  );
}

/* ---------------------------------------------------------------- achievements */

export function AchievementEditor({ achievement, onDone }: { achievement?: Achievement; onDone?: () => void }) {
  const [state, action, busy] = useActionState(saveAchievement, null);
  const [icon, setIcon] = useState(achievement?.icon ?? "trophy");
  const [type, setType] = useState<string>(achievement?.condition_type ?? "streak");
  const id = achievement?.id ?? "new";
  useEffect(() => {
    if (state?.ok) onDone?.();
  }, [state, onDone]);
  return (
    <Form action={action} busy={busy} state={state} className="space-y-3">
      {achievement && <input type="hidden" name="id" value={achievement.id} />}
      <div className="grid gap-3 sm:grid-cols-2">
        <div>
          <Label htmlFor={`an-${id}`}>Name</Label>
          <Input id={`an-${id}`} name="name" defaultValue={achievement?.name} required maxLength={40} className="uppercase" />
        </div>
        <div>
          <Label htmlFor={`ap-${id}`}>Point reward</Label>
          <Input id={`ap-${id}`} name="points_reward" type="number" min={0} max={1000} defaultValue={achievement?.points_reward ?? 10} required />
        </div>
      </div>
      <div>
        <Label htmlFor={`ad-${id}`}>Description</Label>
        <Input id={`ad-${id}`} name="description" defaultValue={achievement?.description} required maxLength={200} />
      </div>
      <div className="grid gap-3 sm:grid-cols-2">
        <div>
          <Label htmlFor={`ac-${id}`}>Unlock condition</Label>
          <Select id={`ac-${id}`} name="condition_type" value={type} onChange={(e) => setType(e.target.value)}>
            {CONDITION_TYPES.map((c) => (
              <option key={c} value={c}>
                {CONDITION_LABELS[c]}
              </option>
            ))}
          </Select>
        </div>
        <div>
          <Label htmlFor={`av-${id}`}>Condition value</Label>
          <Input
            id={`av-${id}`}
            name="condition_value"
            type="number"
            min={0}
            max={100000}
            defaultValue={achievement?.condition_value ?? 1}
            disabled={type === "manual" || type === "challenge_complete" || type === "first_checkin"}
          />
        </div>
      </div>
      <div>
        <Label>Icon</Label>
        <input type="hidden" name="icon" value={icon} />
        <div className="flex flex-wrap gap-1.5">
          {Object.keys(ACHIEVEMENT_ICONS).map((name) => (
            <button
              key={name}
              type="button"
              onClick={() => setIcon(name)}
              aria-label={name}
              aria-pressed={icon === name}
              className={cn(
                "grid size-9 place-items-center rounded-lg border transition",
                icon === name ? "border-neon bg-neon/10 text-neon" : "border-line-strong bg-panel-2 text-faint hover:text-ink",
              )}
            >
              <AchievementIcon name={name} className="size-4" />
            </button>
          ))}
        </div>
      </div>
      <label className="flex items-center gap-2 text-sm">
        <input type="checkbox" name="is_active" defaultChecked={achievement?.is_active ?? true} className="size-4 accent-[#3dff8b]" /> Active
      </label>
      <FormMessage state={state} />
      <SubmitButton size="sm">{achievement ? "Save achievement" : "Create achievement"}</SubmitButton>
    </Form>
  );
}

export function AchievementRow({ achievement, holders }: { achievement: Achievement; holders: string[] }) {
  const [editing, setEditing] = useState(false);
  const { pending, run } = useAction();
  return (
    <li className="p-4 sm:px-5">
      <div className="flex items-start gap-3">
        <span className={cn("grid size-10 shrink-0 place-items-center rounded-xl border", achievement.is_active ? "border-neon/40 text-neon" : "border-line-strong text-faint")}>
          <AchievementIcon name={achievement.icon} className="size-4" />
        </span>
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <p className="font-semibold">{achievement.name}</p>
            {!achievement.is_active && <Badge>Inactive</Badge>}
            <Badge tone="neon">+{achievement.points_reward}</Badge>
          </div>
          <p className="text-sm text-dim">{achievement.description}</p>
          <p className="mt-0.5 font-mono text-[10px] uppercase tracking-wider text-faint">
            {CONDITION_LABELS[achievement.condition_type]}
            {achievement.condition_type !== "manual" && ` · ${achievement.condition_value}`}
            {holders.length > 0 && ` · unlocked by ${holders.join(", ")}`}
          </p>
        </div>
        <Button size="sm" variant="ghost" onClick={() => setEditing((e) => !e)} aria-label="Edit achievement">
          {editing ? <X className="size-3.5" /> : <Pencil className="size-3.5" />}
        </Button>
        {holders.length === 0 && (
          <Button size="sm" variant="ghost" disabled={pending} onClick={() => run(() => deleteAchievement(achievement.id), `Delete ${achievement.name}?`)} aria-label="Delete achievement">
            <Trash2 className="size-3.5 text-alert" />
          </Button>
        )}
      </div>
      {editing && (
        <div className="mt-4 rounded-xl border border-line bg-base/60 p-4">
          <AchievementEditor achievement={achievement} onDone={() => setEditing(false)} />
        </div>
      )}
    </li>
  );
}

export function GrantAchievementForm({ players, achievements }: { players: { id: string; username: string }[]; achievements: Achievement[] }) {
  const [state, action, busy] = useActionState(grantAchievement, null);
  return (
    <Form action={action} busy={busy} state={state} resetOnSuccess className="grid items-end gap-3 sm:grid-cols-[1fr_1.5fr_auto]">
      <div>
        <Label htmlFor="g-user">Operative</Label>
        <Select id="g-user" name="user_id" defaultValue="" required>
          <option value="" disabled>
            Select…
          </option>
          {players.map((p) => (
            <option key={p.id} value={p.id}>
              {p.username}
            </option>
          ))}
        </Select>
      </div>
      <div>
        <Label htmlFor="g-ach">Achievement</Label>
        <Select id="g-ach" name="achievement_id" defaultValue="" required>
          <option value="" disabled>
            Select…
          </option>
          {achievements.map((a) => (
            <option key={a.id} value={a.id}>
              {a.name} (+{a.points_reward})
            </option>
          ))}
        </Select>
      </div>
      <SubmitButton>Grant</SubmitButton>
      <div className="sm:col-span-3">
        <FormMessage state={state} />
      </div>
    </Form>
  );
}

/* ---------------------------------------------------------------- settings */

export function SettingsForm({ settings }: { settings: ChallengeSettings }) {
  const [state, action, busy] = useActionState(saveSettings, null);
  return (
    <Form action={action} busy={busy} state={state} className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2">
        <div>
          <Label htmlFor="s-name">Operation name</Label>
          <Input id="s-name" name="name" defaultValue={settings.name} required maxLength={40} />
        </div>
        <div>
          <Label htmlFor="s-tz">Timezone (IANA)</Label>
          <Input id="s-tz" name="timezone" defaultValue={settings.timezone} required placeholder="Europe/Ljubljana" />
        </div>
        <div>
          <Label htmlFor="s-start">Start date</Label>
          <Input id="s-start" name="start_date" type="date" defaultValue={settings.start_date} required />
        </div>
        <div>
          <Label htmlFor="s-end">End date</Label>
          <Input id="s-end" name="end_date" type="date" defaultValue={settings.end_date} required />
        </div>
        <div>
          <Label htmlFor="s-nstart">Night owl window starts (hour)</Label>
          <Input id="s-nstart" name="night_owl_start_hour" type="number" min={0} max={23} defaultValue={settings.night_owl_start_hour} required />
        </div>
        <div>
          <Label htmlFor="s-nend">Night owl window ends (hour)</Label>
          <Input id="s-nend" name="night_owl_end_hour" type="number" min={0} max={23} defaultValue={settings.night_owl_end_hour} required />
        </div>
        <div>
          <Label htmlFor="s-early">Early bird before (hour)</Label>
          <Input id="s-early" name="early_bird_hour" type="number" min={1} max={23} defaultValue={settings.early_bird_hour} required />
        </div>
        <label className="flex h-11 items-center gap-2 self-end text-sm">
          <input type="checkbox" name="is_active" defaultChecked={settings.is_active} className="size-4 accent-[#3dff8b]" /> Operation active (uncheck to pause check-ins)
        </label>
      </div>
      <p className="text-xs text-faint">Changing dates re-evaluates both ledgers. Points already earned for check-ins outside the new window are reversed with a visible transaction.</p>
      <FormMessage state={state} />
      <SubmitButton>Update parameters</SubmitButton>
    </Form>
  );
}
