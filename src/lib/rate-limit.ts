import "server-only";
import { headers } from "next/headers";

/**
 * Best-effort in-memory limiter for unauthenticated endpoints (login/register).
 * Authenticated actions are rate limited inside PostgreSQL (check_rate_limit),
 * and Supabase Auth applies its own limits on top.
 */
const buckets = new Map<string, number[]>();

export async function limitByIp(action: string, max: number, windowMs: number) {
  const h = await headers();
  const ip = (h.get("x-forwarded-for") ?? h.get("x-real-ip") ?? "local").split(",")[0].trim();
  const key = `${action}:${ip}`;
  const now = Date.now();
  const hits = (buckets.get(key) ?? []).filter((t) => now - t < windowMs);
  if (hits.length >= max) return false;
  hits.push(now);
  buckets.set(key, hits);
  if (buckets.size > 5000) buckets.clear();
  return true;
}
