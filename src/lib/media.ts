import "server-only";
import { MEDIA_BUCKET } from "@/lib/env";
import type { ServerSupabase } from "@/lib/supabase/server";

/** Creates short-lived signed URLs for private storage objects (RLS-checked). */
export async function signPaths(supabase: ServerSupabase, paths: (string | null | undefined)[], expiresIn = 60 * 60) {
  const unique = [...new Set(paths.filter((p): p is string => Boolean(p)))];
  const map: Record<string, string> = {};
  if (unique.length === 0) return map;
  const { data } = await supabase.storage.from(MEDIA_BUCKET).createSignedUrls(unique, expiresIn);
  for (const item of data ?? []) {
    if (item.path && item.signedUrl) map[item.path] = item.signedUrl;
  }
  return map;
}
