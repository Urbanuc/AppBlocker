/** Public Supabase settings. Both values are safe to expose to the browser. */
export const SUPABASE_URL = process.env.NEXT_PUBLIC_SUPABASE_URL ?? "";
export const SUPABASE_KEY =
  process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY ?? process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY ?? "";

export function isSupabaseConfigured() {
  return SUPABASE_URL.startsWith("http") && SUPABASE_KEY.length > 20;
}

export const MEDIA_BUCKET = "nnn-media";
