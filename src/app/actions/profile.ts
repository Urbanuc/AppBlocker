"use server";

import { revalidatePath } from "next/cache";
import { friendlyError } from "@/lib/errors";
import { createClient } from "@/lib/supabase/server";
import type { ActionResult } from "@/lib/types";
import { deleteObject, getFile, uploadImage } from "@/lib/upload";
import { firstIssue, profileSchema } from "@/lib/validation";

async function me() {
  const supabase = await createClient();
  const { data } = await supabase.auth.getClaims();
  const id = data?.claims?.sub as string | undefined;
  return { supabase, id };
}

export async function updateProfile(_prev: ActionResult | null, form: FormData): Promise<ActionResult> {
  const parsed = profileSchema.safeParse({ username: form.get("username"), player_title: form.get("player_title") });
  if (!parsed.success) return { ok: false, message: firstIssue(parsed.error) };
  const { supabase, id } = await me();
  if (!id) return { ok: false, message: "Session expired. Log in again." };
  const { error } = await supabase.from("profiles").update(parsed.data).eq("id", id);
  if (error) return { ok: false, message: friendlyError(error) };
  revalidatePath("/", "layout");
  return { ok: true, message: "Dossier updated." };
}

export async function uploadAvatar(_prev: ActionResult | null, form: FormData): Promise<ActionResult> {
  const file = getFile(form, "avatar");
  if (!file) return { ok: false, message: "Choose an image first." };
  const { supabase, id } = await me();
  if (!id) return { ok: false, message: "Session expired. Log in again." };

  const { data: current } = await supabase.from("profiles").select("avatar_url").eq("id", id).single();
  const up = await uploadImage(supabase, file, `avatars/${id}`);
  if (!up.ok) return { ok: false, message: up.message };
  const { error } = await supabase.from("profiles").update({ avatar_url: up.path }).eq("id", id);
  if (error) {
    await deleteObject(supabase, up.path);
    return { ok: false, message: friendlyError(error) };
  }
  await deleteObject(supabase, current?.avatar_url);
  revalidatePath("/", "layout");
  return { ok: true, message: "Avatar updated." };
}

export async function removeAvatar(): Promise<ActionResult> {
  const { supabase, id } = await me();
  if (!id) return { ok: false, message: "Session expired." };
  const { data: current } = await supabase.from("profiles").select("avatar_url").eq("id", id).single();
  const { error } = await supabase.from("profiles").update({ avatar_url: null }).eq("id", id);
  if (error) return { ok: false, message: friendlyError(error) };
  await deleteObject(supabase, current?.avatar_url);
  revalidatePath("/", "layout");
  return { ok: true, message: "Avatar removed." };
}
