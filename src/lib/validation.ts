import { z } from "zod";
import { PLAYER_TITLES } from "@/lib/game";

export const usernameSchema = z
  .string()
  .trim()
  .regex(/^[A-Za-z0-9_-]{3,20}$/, "Username must be 3–20 letters, numbers, _ or -.");

export const loginSchema = z.object({
  email: z.email("Enter a valid email.").max(200),
  password: z.string().min(1, "Password required.").max(200),
});

export const registerSchema = z.object({
  invite: z.string().trim().min(6, "Invite code required.").max(64),
  username: usernameSchema,
  email: z.email("Enter a valid email.").max(200),
  password: z.string().min(8, "Password must be at least 8 characters.").max(200),
});

export const isoDate = z.string().regex(/^\d{4}-\d{2}-\d{2}$/, "Invalid date.");

export const profileSchema = z.object({
  username: usernameSchema,
  player_title: z.enum(PLAYER_TITLES, "Pick a title from the list."),
});

export const dropSchema = z.object({
  title: z.string().trim().min(1, "Title required.").max(80, "Title max 80 characters."),
  caption: z.string().trim().max(500, "Caption max 500 characters."),
  publication_date: isoDate,
  is_published: z.boolean(),
});

export const challengeSchema = z.object({
  title: z.string().trim().min(1, "Title required.").max(80, "Title max 80 characters."),
  description: z.string().trim().max(500, "Description max 500 characters."),
  challenge_date: isoDate,
  is_published: z.boolean(),
});

export const bonusSchema = z.object({
  user_id: z.uuid("Pick an operative."),
  amount: z.coerce
    .number()
    .int("Whole numbers only.")
    .min(-500, "Minimum -500.")
    .max(500, "Maximum 500.")
    .refine((n) => n !== 0, "Amount cannot be zero."),
  reason: z.string().trim().min(3, "Reason required (3+ characters).").max(160),
});

export const settingsSchema = z
  .object({
    name: z.string().trim().min(3, "Name must be 3–40 characters.").max(40),
    start_date: isoDate,
    end_date: isoDate,
    timezone: z.string().trim().min(1).max(64),
    is_active: z.boolean(),
    night_owl_start_hour: z.coerce.number().int().min(0).max(23),
    night_owl_end_hour: z.coerce.number().int().min(0).max(23),
    early_bird_hour: z.coerce.number().int().min(1).max(23),
  })
  .refine((s) => s.end_date >= s.start_date, { message: "End date must be on or after the start date." });

export const CONDITION_TYPES = [
  "first_checkin",
  "streak",
  "total_checkins",
  "night_owl",
  "early_bird",
  "total_points",
  "achievement_count",
  "challenge_complete",
  "daily_challenges",
  "drops_viewed",
  "manual",
] as const;

export const achievementSchema = z.object({
  name: z.string().trim().min(1, "Name required.").max(40),
  description: z.string().trim().min(1, "Description required.").max(200),
  icon: z.string().regex(/^[a-z0-9-]{2,40}$/, "Invalid icon."),
  points_reward: z.coerce.number().int().min(0).max(1000),
  condition_type: z.enum(CONDITION_TYPES),
  condition_value: z.coerce.number().int().min(0).max(100000),
  is_active: z.boolean(),
});

export const ruleSchema = z.object({
  key: z.string().min(1).max(40),
  label: z.string().trim().min(1, "Label required.").max(60),
  amount: z.coerce.number().int().min(0, "Minimum 0.").max(1000, "Maximum 1000."),
  threshold: z.coerce.number().int().min(1).max(92).nullable(),
  is_active: z.boolean(),
});

export function firstIssue(error: z.ZodError) {
  return error.issues[0]?.message ?? "Invalid input.";
}
