"use server";

import { revalidatePath } from "next/cache";
import { z } from "zod";
import { friendlyError } from "@/lib/errors";
import { createClient } from "@/lib/supabase/server";
import type { ActionResult } from "@/lib/types";
import { deleteObject, getFile, uploadImage } from "@/lib/upload";
import {
  achievementSchema,
  bonusSchema,
  challengeSchema,
  dropSchema,
  firstIssue,
  ruleSchema,
  settingsSchema,
} from "@/lib/validation";

/**
 * Every admin action re-checks the role server-side. Row Level Security and
 * SECURITY DEFINER functions enforce the same rule again in the database.
 */
async function admin() {
  const supabase = await createClient();
  const { data } = await supabase.auth.getClaims();
  const id = data?.claims?.sub as string | undefined;
  if (!id) return null;
  const { data: profile } = await supabase.from("profiles").select("role").eq("id", id).maybeSingle();
  if (profile?.role !== "admin") return null;
  return { supabase, id };
}

const FORBIDDEN: ActionResult = { ok: false, message: "Command clearance required." };
const ok = (message: string): ActionResult => {
  revalidatePath("/", "layout");
  return { ok: true, message };
};
const bool = (v: FormDataEntryValue | null) => v === "on" || v === "true" || v === "1";
const uuid = z.uuid();

/* ---------------------------------------------------------------- daily drops */

export async function createDrop(_prev: ActionResult | null, form: FormData): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  const parsed = dropSchema.safeParse({
    title: form.get("title"),
    caption: form.get("caption") ?? "",
    publication_date: form.get("publication_date"),
    is_published: form.get("mode") !== "draft",
  });
  if (!parsed.success) return { ok: false, message: firstIssue(parsed.error) };

  let image_url: string | null = null;
  const file = getFile(form, "image");
  if (file) {
    const up = await uploadImage(a.supabase, file, "drops");
    if (!up.ok) return { ok: false, message: up.message };
    image_url = up.path;
  }
  const { error } = await a.supabase.from("daily_drops").insert({ ...parsed.data, image_url, created_by: a.id });
  if (error) {
    await deleteObject(a.supabase, image_url);
    return { ok: false, message: friendlyError(error) };
  }
  return ok(parsed.data.is_published ? "Drop armed. It goes live on its publication date." : "Drop saved as draft.");
}

export async function updateDrop(_prev: ActionResult | null, form: FormData): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  const id = form.get("id");
  if (!uuid.safeParse(id).success) return { ok: false, message: "Invalid drop." };
  const parsed = dropSchema.safeParse({
    title: form.get("title"),
    caption: form.get("caption") ?? "",
    publication_date: form.get("publication_date"),
    is_published: bool(form.get("is_published")),
  });
  if (!parsed.success) return { ok: false, message: firstIssue(parsed.error) };

  const { data: current } = await a.supabase.from("daily_drops").select("image_url").eq("id", id as string).single();
  let image_url = current?.image_url ?? null;
  const file = getFile(form, "image");
  if (file) {
    const up = await uploadImage(a.supabase, file, "drops");
    if (!up.ok) return { ok: false, message: up.message };
    image_url = up.path;
  }
  const { error } = await a.supabase.from("daily_drops").update({ ...parsed.data, image_url }).eq("id", id as string);
  if (error) return { ok: false, message: friendlyError(error) };
  if (file && current?.image_url) await deleteObject(a.supabase, current.image_url);
  return ok("Drop updated.");
}

export async function setDropPublished(id: string, published: boolean): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  if (!uuid.safeParse(id).success) return { ok: false, message: "Invalid drop." };
  const { error } = await a.supabase.from("daily_drops").update({ is_published: published }).eq("id", id);
  if (error) return { ok: false, message: friendlyError(error) };
  return ok(published ? "Drop published." : "Drop moved back to drafts.");
}

export async function deleteDrop(id: string): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  if (!uuid.safeParse(id).success) return { ok: false, message: "Invalid drop." };
  const { data: current } = await a.supabase.from("daily_drops").select("image_url").eq("id", id).single();
  const { error } = await a.supabase.from("daily_drops").delete().eq("id", id);
  if (error) return { ok: false, message: friendlyError(error) };
  await deleteObject(a.supabase, current?.image_url);
  return ok("Drop deleted.");
}

/* ---------------------------------------------------------------- daily challenges */

export async function createChallenge(_prev: ActionResult | null, form: FormData): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  const parsed = challengeSchema.safeParse({
    title: form.get("title"),
    description: form.get("description") ?? "",
    challenge_date: form.get("challenge_date"),
    is_published: form.get("mode") !== "draft",
  });
  if (!parsed.success) return { ok: false, message: firstIssue(parsed.error) };
  let image_url: string | null = null;
  const file = getFile(form, "image");
  if (file) {
    const up = await uploadImage(a.supabase, file, "challenges");
    if (!up.ok) return { ok: false, message: up.message };
    image_url = up.path;
  }
  const { error } = await a.supabase.from("daily_challenges").insert({ ...parsed.data, image_url, created_by: a.id });
  if (error) {
    await deleteObject(a.supabase, image_url);
    return { ok: false, message: friendlyError(error) };
  }
  return ok("Challenge created.");
}

export async function setChallengePublished(id: string, published: boolean): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  if (!uuid.safeParse(id).success) return { ok: false, message: "Invalid challenge." };
  const { error } = await a.supabase.from("daily_challenges").update({ is_published: published }).eq("id", id);
  if (error) return { ok: false, message: friendlyError(error) };
  return ok(published ? "Challenge published." : "Challenge unpublished.");
}

export async function deleteChallenge(id: string): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  if (!uuid.safeParse(id).success) return { ok: false, message: "Invalid challenge." };
  const { data: current } = await a.supabase.from("daily_challenges").select("image_url").eq("id", id).single();
  const { error } = await a.supabase.from("daily_challenges").delete().eq("id", id);
  if (error) return { ok: false, message: friendlyError(error) };
  await deleteObject(a.supabase, current?.image_url);
  return ok("Challenge deleted.");
}

/* ---------------------------------------------------------------- points */

export async function awardBonus(_prev: ActionResult | null, form: FormData): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  const parsed = bonusSchema.safeParse({ user_id: form.get("user_id"), amount: form.get("amount"), reason: form.get("reason") });
  if (!parsed.success) return { ok: false, message: firstIssue(parsed.error) };
  const { error } = await a.supabase.rpc("admin_award_bonus", {
    p_user: parsed.data.user_id,
    p_amount: parsed.data.amount,
    p_reason: parsed.data.reason,
  });
  if (error) return { ok: false, message: friendlyError(error) };
  return ok(`${parsed.data.amount > 0 ? "+" : ""}${parsed.data.amount} points recorded.`);
}

export async function saveRule(_prev: ActionResult | null, form: FormData): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  const thresholdRaw = form.get("threshold");
  const parsed = ruleSchema.safeParse({
    key: form.get("key"),
    label: form.get("label"),
    amount: form.get("amount"),
    threshold: thresholdRaw === null || thresholdRaw === "" ? null : thresholdRaw,
    is_active: bool(form.get("is_active")),
  });
  if (!parsed.success) return { ok: false, message: firstIssue(parsed.error) };
  const { key, ...rest } = parsed.data;
  const update = rest.threshold === null ? { label: rest.label, amount: rest.amount, is_active: rest.is_active } : rest;
  const { error } = await a.supabase.from("point_rules").update(update).eq("key", key);
  if (error) return { ok: false, message: friendlyError(error) };
  return ok("Rule saved. New awards use the updated values.");
}

export async function recalculateAll(): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  const { error } = await a.supabase.rpc("admin_recalculate_all");
  if (error) return { ok: false, message: friendlyError(error) };
  return ok("Ledgers reconciled.");
}

/* ---------------------------------------------------------------- achievements */

export async function saveAchievement(_prev: ActionResult | null, form: FormData): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  const parsed = achievementSchema.safeParse({
    name: form.get("name"),
    description: form.get("description"),
    icon: form.get("icon"),
    points_reward: form.get("points_reward"),
    condition_type: form.get("condition_type"),
    condition_value: form.get("condition_value"),
    is_active: bool(form.get("is_active")),
  });
  if (!parsed.success) return { ok: false, message: firstIssue(parsed.error) };
  const id = form.get("id");
  const values = { ...parsed.data, name: parsed.data.name.toUpperCase() };
  if (id) {
    if (!uuid.safeParse(id).success) return { ok: false, message: "Invalid achievement." };
    const { error } = await a.supabase.from("achievements").update(values).eq("id", id as string);
    if (error) return { ok: false, message: friendlyError(error) };
  } else {
    const code =
      values.name
        .toLowerCase()
        .replace(/[^a-z0-9]+/g, "_")
        .replace(/^_|_$/g, "")
        .slice(0, 30) || "custom";
    const { error } = await a.supabase
      .from("achievements")
      .insert({ ...values, code: `${code}_${Math.random().toString(36).slice(2, 6)}`, sort_order: 500 });
    if (error) return { ok: false, message: friendlyError(error) };
  }
  // newly reachable achievements unlock right away
  await a.supabase.rpc("admin_recalculate_all");
  return ok(id ? "Achievement updated." : "Achievement created.");
}

export async function deleteAchievement(id: string): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  if (!uuid.safeParse(id).success) return { ok: false, message: "Invalid achievement." };
  const { error } = await a.supabase.from("achievements").delete().eq("id", id);
  if (error) return { ok: false, message: friendlyError(error) };
  return ok("Achievement deleted.");
}

export async function grantAchievement(_prev: ActionResult | null, form: FormData): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  const parsed = z.object({ user_id: z.uuid("Pick an operative."), achievement_id: z.uuid("Pick an achievement.") }).safeParse({
    user_id: form.get("user_id"),
    achievement_id: form.get("achievement_id"),
  });
  if (!parsed.success) return { ok: false, message: firstIssue(parsed.error) };
  const { error } = await a.supabase.rpc("admin_grant_achievement", { p_user: parsed.data.user_id, p_achievement: parsed.data.achievement_id });
  if (error) return { ok: false, message: friendlyError(error) };
  return ok("Achievement granted.");
}

/* ---------------------------------------------------------------- settings / invites */

export async function saveSettings(_prev: ActionResult | null, form: FormData): Promise<ActionResult> {
  const a = await admin();
  if (!a) return FORBIDDEN;
  const parsed = settingsSchema.safeParse({
    name: form.get("name"),
    start_date: form.get("start_date"),
    end_date: form.get("end_date"),
    timezone: form.get("timezone"),
    is_active: bool(form.get("is_active")),
    night_owl_start_hour: form.get("night_owl_start_hour"),
    night_owl_end_hour: form.get("night_owl_end_hour"),
    early_bird_hour: form.get("early_bird_hour"),
  });
  if (!parsed.success) return { ok: false, message: firstIssue(parsed.error) };
  const { error } = await a.supabase.from("challenge_settings").update(parsed.data).eq("id", 1);
  if (error) return { ok: false, message: friendlyError(error) };
  return ok("Operation parameters updated. Both ledgers reconciled.");
}

// eslint-disable-next-line @typescript-eslint/no-unused-vars
export async function createInvite(_prev: ActionResult<string> | null): Promise<ActionResult<string>> {
  const a = await admin();
  if (!a) return { ok: false, message: "Command clearance required." };
  const { data, error } = await a.supabase.rpc("admin_create_invite");
  if (error) return { ok: false, message: friendlyError(error) };
  return { ok: true, message: "Invite generated. It is shown only once and expires in 7 days.", data: data as string };
}
