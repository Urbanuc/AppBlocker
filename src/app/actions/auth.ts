"use server";

import { headers } from "next/headers";
import { redirect } from "next/navigation";
import { friendlyError } from "@/lib/errors";
import { limitByIp } from "@/lib/rate-limit";
import { createClient } from "@/lib/supabase/server";
import type { ActionResult } from "@/lib/types";
import { firstIssue, loginSchema, registerSchema } from "@/lib/validation";

export async function login(_prev: ActionResult | null, form: FormData): Promise<ActionResult> {
  const parsed = loginSchema.safeParse({ email: form.get("email"), password: form.get("password") });
  if (!parsed.success) return { ok: false, message: firstIssue(parsed.error) };
  if (!(await limitByIp("login", 10, 10 * 60_000))) {
    return { ok: false, message: "Too many attempts. Wait a few minutes." };
  }

  const supabase = await createClient();
  const { error } = await supabase.auth.signInWithPassword(parsed.data);
  if (error) return { ok: false, message: friendlyError(error, "Invalid credentials. Access denied.") };
  redirect("/");
}

const INVITE_MESSAGES: Record<string, string> = {
  group_full: "This private operation already has two operatives. Registration is closed.",
  invalid_invite: "Invalid, used or expired invite code.",
  invalid_username: "Username must be 3–20 letters, numbers, _ or -.",
  username_taken: "That username is already taken.",
};

export async function register(_prev: ActionResult | null, form: FormData): Promise<ActionResult> {
  const parsed = registerSchema.safeParse({
    invite: form.get("invite"),
    username: form.get("username"),
    email: form.get("email"),
    password: form.get("password"),
  });
  if (!parsed.success) return { ok: false, message: firstIssue(parsed.error) };
  if (!(await limitByIp("register", 6, 30 * 60_000))) {
    return { ok: false, message: "Too many attempts. Wait a while before trying again." };
  }

  const { invite, username, email, password } = parsed.data;
  const supabase = await createClient();

  // Friendly pre-check. The database trigger enforces the same rules atomically.
  const { data: status, error: checkError } = await supabase.rpc("validate_invite", { p_code: invite, p_username: username });
  if (checkError) return { ok: false, message: "Registration service unavailable. Is the database migrated?" };
  if (status !== "ok") return { ok: false, message: INVITE_MESSAGES[status as string] ?? "Registration rejected." };

  const h = await headers();
  const origin = h.get("origin") ?? `https://${h.get("host")}`;
  const { data, error } = await supabase.auth.signUp({
    email,
    password,
    options: {
      data: { invite_code: invite, username },
      emailRedirectTo: `${origin}/auth/callback`,
    },
  });
  if (error) {
    return { ok: false, message: friendlyError(error, "Registration rejected by command. Check your invite code and try again.") };
  }
  if (data.session) redirect("/");
  return {
    ok: true,
    message: "Enlistment received. Confirm your email address, then log in.",
  };
}

export async function logout() {
  const supabase = await createClient();
  await supabase.auth.signOut();
  redirect("/login");
}
