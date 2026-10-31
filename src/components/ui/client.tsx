"use client";
import { motion } from "framer-motion";
import { LoaderCircle } from "lucide-react";
import { createContext, startTransition, useContext, useEffect, useRef, type ComponentProps } from "react";
import { useFormStatus } from "react-dom";
import { cn } from "@/lib/cn";
import { buttonClass } from "@/components/ui/primitives";

export function ProgressBar({ value, tone = "neon", className, label }: { value: number; tone?: "neon" | "alert" | "amber"; className?: string; label?: string }) {
  const pct = Math.max(0, Math.min(100, value));
  const color = { neon: "bg-neon", alert: "bg-alert", amber: "bg-amber" }[tone];
  return (
    <div
      className={cn("relative h-2 w-full overflow-hidden rounded-full bg-line", className)}
      role="progressbar"
      aria-valuenow={Math.round(pct)}
      aria-valuemin={0}
      aria-valuemax={100}
      aria-label={label}
    >
      <motion.div
        className={cn("absolute inset-y-0 left-0 rounded-full", color)}
        initial={{ width: 0 }}
        animate={{ width: `${pct}%` }}
        transition={{ duration: 1.1, ease: [0.22, 1, 0.36, 1] }}
        style={{ boxShadow: tone === "neon" ? "0 0 12px rgb(61 255 139 / 0.6)" : undefined }}
      />
    </div>
  );
}

const FormBusy = createContext<boolean | null>(null);

/**
 * Form for useActionState actions. Unlike `<form action>`, it does not let React
 * auto-reset the fields after every submission — values survive validation
 * errors, and the form is only cleared on success when `resetOnSuccess` is set.
 */
export function Form({
  action,
  busy,
  state,
  resetOnSuccess,
  children,
  ...props
}: Omit<ComponentProps<"form">, "action" | "onSubmit"> & {
  action: (data: FormData) => void;
  busy: boolean;
  state?: { ok: boolean } | null;
  resetOnSuccess?: boolean;
}) {
  const ref = useRef<HTMLFormElement>(null);
  useEffect(() => {
    if (resetOnSuccess && state?.ok) ref.current?.reset();
  }, [state, resetOnSuccess]);
  return (
    <FormBusy value={busy}>
      <form
        ref={ref}
        {...props}
        onSubmit={(e) => {
          e.preventDefault();
          const data = new FormData(e.currentTarget);
          startTransition(() => action(data));
        }}
      >
        {children}
      </form>
    </FormBusy>
  );
}

export function SubmitButton({
  children,
  pendingText,
  variant = "primary",
  size = "md",
  className,
  ...props
}: ComponentProps<"button"> & { pendingText?: string; variant?: "primary" | "outline" | "ghost" | "danger"; size?: "sm" | "md" | "lg" }) {
  const busy = useContext(FormBusy);
  const status = useFormStatus();
  const pending = busy ?? status.pending;
  return (
    <button type="submit" disabled={pending || props.disabled} className={cn(buttonClass(variant, size), className)} {...props}>
      {pending && <LoaderCircle className="size-4 animate-spin" aria-hidden />}
      {pending ? (pendingText ?? "TRANSMITTING…") : children}
    </button>
  );
}

export function FormMessage({ state }: { state: { ok: boolean; message: string } | null | undefined }) {
  if (!state?.message) return null;
  return (
    <p
      role="status"
      className={cn(
        "rounded-lg border px-3 py-2 font-mono text-xs",
        state.ok ? "border-neon/30 bg-neon/5 text-neon" : "border-alert/30 bg-alert/5 text-alert",
      )}
    >
      {state.message}
    </p>
  );
}
