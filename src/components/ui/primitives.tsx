import type { ComponentProps, ReactNode } from "react";
import type { LucideIcon } from "lucide-react";
import { cn } from "@/lib/cn";
import type { Tone } from "@/lib/game";

export function Card({ className, glow, ...props }: ComponentProps<"section"> & { glow?: "neon" | "alert" }) {
  return (
    <section
      className={cn(
        "relative rounded-2xl border border-line bg-panel/90 backdrop-blur-sm",
        glow === "neon" && "border-neon/40 glow-neon",
        glow === "alert" && "border-alert/40 glow-alert",
        className,
      )}
      {...props}
    />
  );
}

export function CardHeader({
  title,
  kicker,
  icon: Icon,
  action,
  className,
}: {
  title: ReactNode;
  kicker?: ReactNode;
  icon?: LucideIcon;
  action?: ReactNode;
  className?: string;
}) {
  return (
    <header className={cn("flex items-start justify-between gap-3 border-b border-line px-4 py-3 sm:px-5", className)}>
      <div className="flex min-w-0 items-center gap-3">
        {Icon && (
          <span className="grid size-8 shrink-0 place-items-center rounded-lg border border-line-strong bg-panel-2 text-neon">
            <Icon className="size-4" aria-hidden />
          </span>
        )}
        <div className="min-w-0">
          {kicker && <p className="font-mono text-[10px] uppercase tracking-[0.2em] text-faint">{kicker}</p>}
          <h2 className="truncate text-sm font-semibold uppercase tracking-[0.12em] text-ink">{title}</h2>
        </div>
      </div>
      {action && <div className="shrink-0">{action}</div>}
    </header>
  );
}

const TONES: Record<Tone | "neon", string> = {
  ok: "border-neon/40 bg-neon/10 text-neon",
  neon: "border-neon/40 bg-neon/10 text-neon",
  warn: "border-amber/40 bg-amber/10 text-amber",
  danger: "border-alert/40 bg-alert/10 text-alert",
  muted: "border-line-strong bg-panel-2 text-dim",
};

export function Badge({ tone = "muted", className, children, dot }: { tone?: Tone | "neon"; className?: string; children: ReactNode; dot?: boolean }) {
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1.5 rounded-md border px-2 py-0.5 font-mono text-[10px] font-medium uppercase tracking-[0.14em] whitespace-nowrap",
        TONES[tone],
        className,
      )}
    >
      {dot && <StatusDot tone={tone === "neon" ? "ok" : tone} />}
      {children}
    </span>
  );
}

export function StatusDot({ tone = "ok", pulse }: { tone?: Tone; pulse?: boolean }) {
  const color = { ok: "bg-neon", warn: "bg-amber", danger: "bg-alert", muted: "bg-faint" }[tone];
  return <span className={cn("inline-block size-1.5 shrink-0 rounded-full", color, pulse && "animate-pulse-ring")} aria-hidden />;
}

type ButtonVariant = "primary" | "outline" | "ghost" | "danger";
export function buttonClass(variant: ButtonVariant = "outline", size: "sm" | "md" | "lg" = "md") {
  return cn(
    "inline-flex items-center justify-center gap-2 rounded-xl font-semibold uppercase tracking-[0.12em] transition select-none",
    "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-neon disabled:pointer-events-none disabled:opacity-40",
    "active:scale-[0.98]",
    size === "sm" && "h-8 px-3 text-[11px]",
    size === "md" && "h-10 px-4 text-xs",
    size === "lg" && "h-12 px-5 text-sm",
    variant === "primary" && "bg-neon text-void hover:bg-neon-soft shadow-[0_0_24px_-6px_rgb(61_255_139/0.7)]",
    variant === "outline" && "border border-line-strong bg-panel-2 text-ink hover:border-neon/50 hover:text-neon",
    variant === "ghost" && "text-dim hover:bg-panel-2 hover:text-ink",
    variant === "danger" && "border border-alert/40 bg-alert/10 text-alert hover:bg-alert/20",
  );
}

export function Button({
  variant,
  size,
  className,
  ...props
}: ComponentProps<"button"> & { variant?: ButtonVariant; size?: "sm" | "md" | "lg" }) {
  return <button className={cn(buttonClass(variant, size), className)} {...props} />;
}

export function Label({ className, ...props }: ComponentProps<"label">) {
  return <label className={cn("mb-1.5 block font-mono text-[10px] uppercase tracking-[0.2em] text-dim", className)} {...props} />;
}

const fieldClass =
  "w-full rounded-xl border border-line-strong bg-base px-3 py-2.5 text-sm text-ink placeholder:text-faint transition focus:border-neon/60 focus:outline-none focus:ring-2 focus:ring-neon/20 disabled:opacity-50";

export function Input({ className, ...props }: ComponentProps<"input">) {
  return <input className={cn(fieldClass, "h-11", className)} {...props} />;
}

export function Textarea({ className, ...props }: ComponentProps<"textarea">) {
  return <textarea className={cn(fieldClass, "min-h-24 resize-y", className)} {...props} />;
}

export function Select({ className, ...props }: ComponentProps<"select">) {
  return <select className={cn(fieldClass, "h-11 appearance-none", className)} {...props} />;
}

export function Stat({ label, value, sub, accent }: { label: string; value: ReactNode; sub?: ReactNode; accent?: boolean }) {
  return (
    <div className="min-w-0 rounded-xl border border-line bg-base/60 px-3 py-2.5">
      <p className="truncate font-mono text-[10px] uppercase tracking-[0.18em] text-faint">{label}</p>
      <p className={cn("mt-1 truncate font-mono text-xl font-bold tabular-nums", accent ? "text-neon" : "text-ink")}>{value}</p>
      {sub && <p className="mt-0.5 truncate font-mono text-[10px] text-dim">{sub}</p>}
    </div>
  );
}

export function EmptyState({ icon: Icon, title, children }: { icon: LucideIcon; title: string; children?: ReactNode }) {
  return (
    <div className="flex flex-col items-center gap-3 px-6 py-10 text-center">
      <span className="grid size-12 place-items-center rounded-2xl border border-line-strong bg-panel-2 text-faint">
        <Icon className="size-5" aria-hidden />
      </span>
      <p className="font-mono text-xs uppercase tracking-[0.2em] text-dim">{title}</p>
      {children && <div className="max-w-sm text-sm text-faint">{children}</div>}
    </div>
  );
}

export function PageTitle({ kicker, title, children }: { kicker: string; title: string; children?: ReactNode }) {
  return (
    <div className="mb-5 flex flex-wrap items-end justify-between gap-3">
      <div>
        <p className="font-mono text-[10px] uppercase tracking-[0.3em] text-neon/80">{kicker}</p>
        <h1 className="mt-1 text-2xl font-bold uppercase tracking-[0.08em] text-ink sm:text-3xl">{title}</h1>
      </div>
      {children}
    </div>
  );
}

export function Avatar({ name, src, size = "md", me }: { name: string; src?: string | null; size?: "sm" | "md" | "lg" | "xl"; me?: boolean }) {
  const dims = { sm: "size-8 text-[11px]", md: "size-11 text-sm", lg: "size-14 text-base", xl: "size-20 text-xl" }[size];
  const letters = name
    .replace(/[^A-Za-z0-9]/g, "")
    .slice(0, 2)
    .toUpperCase();
  return (
    <span
      className={cn(
        "relative grid shrink-0 place-items-center overflow-hidden rounded-xl border font-mono font-bold",
        me ? "border-neon/50 bg-neon-deep text-neon" : "border-line-strong bg-panel-2 text-dim",
        dims,
      )}
    >
      {src ? (
        // eslint-disable-next-line @next/next/no-img-element
        <img src={src} alt={`${name} avatar`} className="size-full object-cover" />
      ) : (
        letters || "??"
      )}
    </span>
  );
}
