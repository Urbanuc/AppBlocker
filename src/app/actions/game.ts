"use server";

import { revalidatePath } from "next/cache";
import { z } from "zod";
import { friendlyError } from "@/lib/errors";
import { createClient } from "@/lib/supabase/server";
import type { ActionResult, CheckinResponse, RpcSummary } from "@/lib/types";

const responseSchema = z.enum(["completed", "standing", "skip"]);

async function authed() {
  const supabase = await createClient();
  const { data } = await supabase.auth.getClaims();
  if (!data?.claims?.sub) throw new Error("NNN_NOT_MEMBER");
  return supabase;
}

function done(message: string, data?: RpcSummary): ActionResult<RpcSummary> {
  revalidatePath("/", "layout");
  return { ok: true, message, data };
}

export async function submitCheckin(response: CheckinResponse): Promise<ActionResult<RpcSummary>> {
  const parsed = responseSchema.safeParse(response);
  if (!parsed.success) return { ok: false, message: "Invalid report type." };
  try {
    const supabase = await authed();
    const { data, error } = await supabase.rpc("submit_checkin", { p_response: parsed.data });
    if (error) return { ok: false, message: friendlyError(error) };
    return done("Report logged. The Council has been informed.", data as RpcSummary);
  } catch (e) {
    return { ok: false, message: friendlyError(e) };
  }
}

export async function changeCheckin(_prev: ActionResult<RpcSummary> | null, form: FormData): Promise<ActionResult<RpcSummary>> {
  const parsed = z
    .object({ response: responseSchema, reason: z.string().trim().min(3, "Give a reason (3+ characters).").max(200) })
    .safeParse({ response: form.get("response"), reason: form.get("reason") });
  if (!parsed.success) return { ok: false, message: parsed.error.issues[0]?.message ?? "Invalid input." };
  try {
    const supabase = await authed();
    const { data, error } = await supabase.rpc("change_checkin", { p_response: parsed.data.response, p_reason: parsed.data.reason });
    if (error) return { ok: false, message: friendlyError(error) };
    return done("Report amended. Audit record filed.", data as RpcSummary);
  } catch (e) {
    return { ok: false, message: friendlyError(e) };
  }
}

export async function markDropViewed(dropId: string): Promise<ActionResult<RpcSummary>> {
  if (!z.uuid().safeParse(dropId).success) return { ok: false, message: "Invalid drop." };
  try {
    const supabase = await authed();
    const { data, error } = await supabase.rpc("mark_drop_viewed", { p_drop_id: dropId });
    if (error) return { ok: false, message: friendlyError(error) };
    return done("Drop opened.", data as RpcSummary);
  } catch (e) {
    return { ok: false, message: friendlyError(e) };
  }
}

export async function completeChallenge(_prev: ActionResult<RpcSummary> | null, form: FormData): Promise<ActionResult<RpcSummary>> {
  const parsed = z
    .object({ id: z.uuid(), response: z.string().trim().max(280, "Max 280 characters.") })
    .safeParse({ id: form.get("challenge_id"), response: form.get("response") ?? "" });
  if (!parsed.success) return { ok: false, message: parsed.error.issues[0]?.message ?? "Invalid input." };
  try {
    const supabase = await authed();
    const { data, error } = await supabase.rpc("complete_daily_challenge", { p_challenge_id: parsed.data.id, p_response: parsed.data.response });
    if (error) return { ok: false, message: friendlyError(error) };
    return done("Challenge complete. Nice work, operative.", data as RpcSummary);
  } catch (e) {
    return { ok: false, message: friendlyError(e) };
  }
}

/* ---------------------------------------------------------------- notifications */

export async function markNotificationRead(id: string): Promise<ActionResult> {
  if (!z.uuid().safeParse(id).success) return { ok: false, message: "Invalid notification." };
  const supabase = await authed();
  const { error } = await supabase.from("notifications").update({ is_read: true }).eq("id", id);
  if (error) return { ok: false, message: friendlyError(error) };
  revalidatePath("/", "layout");
  return { ok: true, message: "Marked as read." };
}

export async function markAllNotificationsRead(): Promise<ActionResult> {
  const supabase = await authed();
  const { error } = await supabase.from("notifications").update({ is_read: true }).eq("is_read", false);
  if (error) return { ok: false, message: friendlyError(error) };
  revalidatePath("/", "layout");
  return { ok: true, message: "All caught up." };
}

export async function clearReadNotifications(): Promise<ActionResult> {
  const supabase = await authed();
  const { error } = await supabase.from("notifications").delete().eq("is_read", true);
  if (error) return { ok: false, message: friendlyError(error) };
  revalidatePath("/", "layout");
  return { ok: true, message: "Read notifications cleared." };
}
