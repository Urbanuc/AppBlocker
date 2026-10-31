"use client";

import Link from "next/link";
import { useActionState } from "react";
import { KeyRound, LogIn, UserPlus } from "lucide-react";
import { login, register } from "@/app/actions/auth";
import { Form, FormMessage, SubmitButton } from "@/components/ui/client";
import { Input, Label } from "@/components/ui/primitives";

export function LoginForm({ linkError }: { linkError?: boolean }) {
  const [state, action, busy] = useActionState(login, linkError ? { ok: false, message: "That link is invalid or expired." } : null);
  return (
    <Form action={action} busy={busy} state={state} className="space-y-4">
      <div>
        <Label htmlFor="email">Operative email</Label>
        <Input id="email" name="email" type="email" autoComplete="email" required placeholder="you@example.com" />
      </div>
      <div>
        <Label htmlFor="password">Passphrase</Label>
        <Input id="password" name="password" type="password" autoComplete="current-password" required placeholder="••••••••" />
      </div>
      <FormMessage state={state} />
      <SubmitButton className="w-full" size="lg" pendingText="AUTHENTICATING…">
        <LogIn className="size-4" aria-hidden /> Authenticate
      </SubmitButton>
      <p className="text-center text-xs text-faint">
        Have an invite code?{" "}
        <Link href="/register" className="text-neon underline-offset-4 hover:underline">
          Enlist here
        </Link>
      </p>
    </Form>
  );
}

export function RegisterForm() {
  const [state, action, busy] = useActionState(register, null);
  if (state?.ok) {
    return (
      <div className="space-y-4">
        <FormMessage state={state} />
        <Link href="/login" className="block text-center text-sm text-neon underline-offset-4 hover:underline">
          Back to login
        </Link>
      </div>
    );
  }
  return (
    <Form action={action} busy={busy} state={state} className="space-y-4">
      <div>
        <Label htmlFor="invite">Invite code</Label>
        <div className="relative">
          <KeyRound className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-faint" aria-hidden />
          <Input id="invite" name="invite" required placeholder="NNN-XXXXXXXXXXXX" className="pl-9 font-mono uppercase" autoComplete="off" />
        </div>
      </div>
      <div>
        <Label htmlFor="username">Callsign (username)</Label>
        <Input id="username" name="username" required minLength={3} maxLength={20} pattern="[A-Za-z0-9_\-]{3,20}" placeholder="ghost_rider" autoComplete="username" />
      </div>
      <div>
        <Label htmlFor="email">Email</Label>
        <Input id="email" name="email" type="email" required autoComplete="email" placeholder="you@example.com" />
      </div>
      <div>
        <Label htmlFor="password">Passphrase (8+ characters)</Label>
        <Input id="password" name="password" type="password" required minLength={8} autoComplete="new-password" placeholder="••••••••" />
      </div>
      <FormMessage state={state} />
      <SubmitButton className="w-full" size="lg" pendingText="PROCESSING ENLISTMENT…">
        <UserPlus className="size-4" aria-hidden /> Enlist
      </SubmitButton>
      <p className="text-center text-xs text-faint">
        Already enlisted?{" "}
        <Link href="/login" className="text-neon underline-offset-4 hover:underline">
          Log in
        </Link>
      </p>
    </Form>
  );
}
