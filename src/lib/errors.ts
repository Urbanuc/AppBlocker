const MESSAGES: Record<string, string> = {
  NNN_NOT_MEMBER: "Access denied. You are not part of this operation.",
  NNN_FORBIDDEN: "Command clearance required. Only the administrator can do that.",
  NNN_INVALID_RESPONSE: "Invalid report type.",
  NNN_NOT_ACTIVE: "The operation is currently paused by command.",
  NNN_OUTSIDE_WINDOW: "Check-ins are only accepted while the operation is running.",
  NNN_VIEW_DROP_FIRST: "Open today's Daily Drop before reporting in.",
  NNN_ALREADY_CHECKED_IN: "You already reported in today. Amend the report instead.",
  NNN_REASON_REQUIRED: "A reason (3–200 characters) is required for the record.",
  NNN_NO_CHECKIN: "No report found for today.",
  NNN_SAME_RESPONSE: "That is already your current report.",
  NNN_TOO_MANY_CHANGES: "Maximum amendments reached for today. The record is sealed.",
  NNN_RATE_LIMITED: "Too many requests. The Council demands patience — try again shortly.",
  NNN_NOT_FOUND: "Target not found or not yet declassified.",
  NNN_CHALLENGE_EXPIRED: "This challenge has expired.",
  NNN_ALREADY_COMPLETED: "Challenge already completed.",
  NNN_TOO_LONG: "Response is too long.",
  NNN_GROUP_FULL: "This private operation already has two operatives.",
  NNN_INVITE_INVALID: "Invalid or expired invite code.",
  NNN_USERNAME_INVALID: "Username must be 3–20 letters, numbers, _ or -.",
  NNN_INVALID_AMOUNT: "Amount must be between -500 and 500 and not zero.",
  NNN_ALREADY_UNLOCKED: "That operative already has this achievement.",
};

/** Turns database / Supabase errors into human-friendly copy. Never leaks internals. */
export function friendlyError(error: unknown, fallback = "Something went wrong. Try again."): string {
  const raw =
    typeof error === "string"
      ? error
      : error && typeof error === "object" && "message" in error
        ? String((error as { message: unknown }).message)
        : "";
  const code = raw.match(/NNN_[A-Z_]+/)?.[0];
  if (code && MESSAGES[code]) return MESSAGES[code];
  if (/duplicate key.*username|profiles_username/i.test(raw)) return "That username is already taken.";
  if (/username_check|profiles_username_check/i.test(raw)) return MESSAGES.NNN_USERNAME_INVALID;
  if (/daily_drops_publication_date_key/i.test(raw)) return "A drop already exists for that date.";
  if (/row-level security|permission denied/i.test(raw)) return MESSAGES.NNN_FORBIDDEN;
  if (/time zone .* not recognized/i.test(raw)) return "Unknown timezone. Use an IANA name like Europe/Ljubljana.";
  if (/challenge_settings_dates/i.test(raw)) return "End date must be after start date (max 93 days).";
  if (/violates foreign key.*user_achievements/i.test(raw)) return "This achievement has been unlocked — deactivate it instead of deleting.";
  if (/Invalid login credentials/i.test(raw)) return "Invalid credentials. Access denied.";
  if (/Email not confirmed/i.test(raw)) return "Confirm your email address first (check your inbox).";
  if (/rate limit/i.test(raw)) return MESSAGES.NNN_RATE_LIMITED;
  return fallback;
}
