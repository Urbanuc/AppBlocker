import type { Achievement, ChallengeSettings, CheckinResponse, PlayerStats } from "@/lib/types";

/* ------------------------------------------------------------------ dates */

/** YYYY-MM-DD for "now" in the given IANA timezone. */
export function todayInTz(tz: string, now: Date = new Date()): string {
  try {
    return new Intl.DateTimeFormat("en-CA", { timeZone: tz, year: "numeric", month: "2-digit", day: "2-digit" }).format(now);
  } catch {
    return now.toISOString().slice(0, 10);
  }
}

function toUtc(date: string) {
  const [y, m, d] = date.slice(0, 10).split("-").map(Number);
  return Date.UTC(y, m - 1, d);
}

/** b - a in whole days for ISO dates. */
export function diffDays(a: string, b: string) {
  return Math.round((toUtc(b) - toUtc(a)) / 86_400_000);
}

export function addDays(date: string, days: number) {
  return new Date(toUtc(date) + days * 86_400_000).toISOString().slice(0, 10);
}

export function formatDate(date: string, opts: Intl.DateTimeFormatOptions = { day: "2-digit", month: "short", year: "numeric" }) {
  return new Intl.DateTimeFormat("en-GB", { ...opts, timeZone: "UTC" }).format(new Date(toUtc(date))).toUpperCase();
}

export function formatDateTime(iso: string, tz: string) {
  try {
    return new Intl.DateTimeFormat("en-GB", {
      timeZone: tz,
      day: "2-digit",
      month: "short",
      hour: "2-digit",
      minute: "2-digit",
    }).format(new Date(iso));
  } catch {
    return new Date(iso).toLocaleString();
  }
}

export function relativeTime(iso: string | null, now: number = Date.now()) {
  if (!iso) return "never";
  const s = Math.max(0, Math.round((now - new Date(iso).getTime()) / 1000));
  if (s < 45) return "just now";
  const m = Math.round(s / 60);
  if (m < 60) return `${m}m ago`;
  const h = Math.round(m / 60);
  if (h < 24) return `${h}h ago`;
  return `${Math.round(h / 24)}d ago`;
}

export const pad2 = (n: number) => String(Math.max(0, n)).padStart(2, "0");

/* ------------------------------------------------------------------ progress */

export type Phase = "pre" | "active" | "ended";

export interface ChallengeProgress {
  phase: Phase;
  today: string;
  day: number; // 1..totalDays (0 before start)
  totalDays: number;
  daysRemaining: number;
  daysUntilStart: number;
  elapsedDays: number; // days fully or partially in play (incl. today)
  percentElapsed: number;
  isPaused: boolean;
}

export function challengeProgress(settings: ChallengeSettings, today: string = todayInTz(settings.timezone)): ChallengeProgress {
  const totalDays = diffDays(settings.start_date, settings.end_date) + 1;
  const sinceStart = diffDays(settings.start_date, today);
  let phase: Phase = "active";
  if (sinceStart < 0) phase = "pre";
  else if (sinceStart >= totalDays) phase = "ended";
  const day = phase === "pre" ? 0 : Math.min(sinceStart + 1, totalDays);
  const elapsedDays = phase === "pre" ? 0 : day;
  return {
    phase,
    today,
    day,
    totalDays,
    daysRemaining: phase === "ended" ? 0 : phase === "pre" ? totalDays : totalDays - day,
    daysUntilStart: phase === "pre" ? -sinceStart : 0,
    elapsedDays,
    percentElapsed: Math.round((elapsedDays / totalDays) * 100),
    isPaused: !settings.is_active,
  };
}

/** Share of player-days that were reported as completed / standing. */
export function groupSurvival(players: PlayerStats[], progress: ChallengeProgress) {
  if (progress.phase === "pre" || players.length === 0) return 100;
  const past = progress.phase === "ended" ? progress.totalDays : progress.elapsedDays - 1;
  const todayReports = progress.phase === "ended" ? 0 : players.filter((p) => p.today_response).length;
  const denominator = players.length * past + todayReports;
  if (denominator <= 0) return 100;
  const success = players.reduce((sum, p) => sum + p.successful_checkins, 0);
  return Math.max(0, Math.min(100, Math.round((success / denominator) * 100)));
}

export const RESPONSES: Record<CheckinResponse, { label: string; short: string; blurb: string; success: boolean }> = {
  completed: {
    label: "CHALLENGE COMPLETED",
    short: "COMPLETED",
    blurb: "Day secured. Discipline confirmed.",
    success: true,
  },
  standing: {
    label: "STILL STANDING",
    short: "STANDING",
    blurb: "Battered, tested — but still standing.",
    success: true,
  },
  skip: {
    label: "SKIP TODAY",
    short: "SKIPPED",
    blurb: "Stand down for today. No points, streak resets.",
    success: false,
  },
};

export type Tone = "ok" | "warn" | "danger" | "muted";

export function survivalStatus(p: PlayerStats, progress: ChallengeProgress): { label: string; tone: Tone } {
  if (progress.phase === "pre") return { label: "STANDBY", tone: "muted" };
  if (progress.phase === "ended") {
    return p.successful_checkins >= progress.totalDays
      ? { label: "LEGENDARY", tone: "ok" }
      : { label: "DISCHARGED", tone: "muted" };
  }
  if (p.today_response === "skip") return { label: "BENCHED", tone: "danger" };
  if (p.today_response) return { label: "ACTIVE", tone: "ok" };
  if (progress.day === 1 || p.yesterday_response === "completed" || p.yesterday_response === "standing") {
    return { label: "AWAITING REPORT", tone: "warn" };
  }
  return { label: "MIA", tone: "danger" };
}

/* ------------------------------------------------------------------ ranks */

const TIERS: [number, string][] = [
  [600, "GENERAL"],
  [400, "COMMANDER"],
  [250, "CAPTAIN"],
  [120, "SERGEANT"],
  [50, "CORPORAL"],
  [0, "CADET"],
];

export function rankTier(points: number) {
  return TIERS.find(([min]) => points >= min)?.[1] ?? "CADET";
}

export interface LeaderboardEntry extends PlayerStats {
  position: number;
  gap: number; // points behind the leader (0 for leader)
  lead: number; // points ahead of next (0 if not leader)
  label: string;
  tier: string;
}

export function buildLeaderboard(players: PlayerStats[]): LeaderboardEntry[] {
  const sorted = [...players].sort(
    (a, b) =>
      b.total_points - a.total_points ||
      b.current_streak - a.current_streak ||
      b.achievements_count - a.achievements_count ||
      a.created_at.localeCompare(b.created_at),
  );
  const top = sorted[0]?.total_points ?? 0;
  const tie = sorted.length > 1 && sorted[0].total_points === sorted[1].total_points;
  return sorted.map((p, i) => {
    const gap = top - p.total_points;
    let label: string;
    if (tie) label = "ELITE SURVIVOR";
    else if (i === 0) label = "SUPREME OPERATIVE";
    else if (gap <= 25) label = "ELITE SURVIVOR";
    else if (gap <= 75) label = "NOVEMBER VETERAN";
    else label = "UNDER OBSERVATION";
    return {
      ...p,
      position: tie ? 1 : i + 1,
      gap,
      lead: i === 0 && sorted[1] ? p.total_points - sorted[1].total_points : 0,
      label,
      tier: rankTier(p.total_points),
    };
  });
}

/* ------------------------------------------------------------------ copy */

export function statusMessage(progress: ChallengeProgress, players: PlayerStats[], survival: number) {
  if (progress.isPaused) return "OPERATION PAUSED BY COMMAND.";
  if (progress.phase === "pre") {
    return progress.daysUntilStart === 1 ? "T-MINUS ONE DAY. PREPARE YOURSELVES." : "STANDBY. OPERATION NOT YET LIVE.";
  }
  if (progress.phase === "ended") return survival >= 90 ? "OPERATION COMPLETE. LEGENDS WERE MADE." : "OPERATION CONCLUDED. THE ARCHIVE IS OPEN.";
  const benched = players.filter((p) => p.today_response === "skip").length;
  const reported = players.filter((p) => p.today_response).length;
  if (progress.daysRemaining <= 3) return "FINAL DAYS. STAY FOCUSED.";
  if (benched === players.length && players.length > 0) return "ALL OPERATIVES BENCHED. THE COUNCIL IS DISAPPOINTED.";
  if (benched > 0) return "AN OPERATIVE HAS STOOD DOWN. MORALE UNDER REVIEW.";
  if (progress.day === 1) return "OPERATION ACTIVE. DAY ONE. NO EXCUSES.";
  if (reported === players.length && players.length > 0) return "BOTH OPERATIVES REMAIN ACTIVE.";
  if (progress.day % 5 === 0) return "THE COUNCIL IS WATCHING.";
  if (survival >= 95) return "PERFECT DISCIPLINE. SUSPICIOUSLY PERFECT.";
  return "OPERATION ACTIVE. AWAITING FIELD REPORTS.";
}

export const PLAYER_TITLES = [
  "RECRUIT",
  "OPERATIVE",
  "THE MONK",
  "IRON WILL",
  "NOVEMBER GHOST",
  "CERTIFIED SURVIVOR",
  "MEME LORD",
  "THE STOIC",
  "FIELD COMMANDER",
  "SILENT GUARDIAN",
  "DISCIPLINE DEALER",
  "CHIEF OF VIBES",
] as const;

/* ------------------------------------------------------------------ the council */

/** Deterministic pseudo-random pick so the council doesn't reshuffle on every render. */
function seeded(seed: string) {
  let h = 2166136261;
  for (let i = 0; i < seed.length; i++) h = Math.imul(h ^ seed.charCodeAt(i), 16777619);
  return () => {
    h = Math.imul(h ^ (h >>> 15), 2246822507);
    h = Math.imul(h ^ (h >>> 13), 3266489909);
    return ((h ^= h >>> 16) >>> 0) / 4294967296;
  };
}

export function councilMessages(progress: ChallengeProgress, players: PlayerStats[], meId: string): string[] {
  const board = buildLeaderboard(players);
  const me = board.find((p) => p.id === meId);
  const other = board.find((p) => p.id !== meId);
  const rand = seeded(`${progress.today}:${meId}`);
  const pick = <T,>(arr: T[]) => arr[Math.floor(rand() * arr.length)];
  const out: string[] = [];

  out.push(
    pick([
      "THE COUNCIL HAS REVIEWED YOUR PERFORMANCE.",
      "THE COUNCIL IS IN SESSION.",
      "INCOMING TRANSMISSION FROM THE COUNCIL.",
      "THE COUNCIL NEVER SLEEPS. NEITHER DO ITS SPREADSHEETS.",
    ]),
  );

  if (progress.phase === "pre") {
    out.push(`OPERATION BEGINS IN ${progress.daysUntilStart} DAY${progress.daysUntilStart === 1 ? "" : "S"}. HYDRATE. STRETCH. PREPARE.`);
    out.push("ALL OPERATIVES: REVIEW YOUR LIFE CHOICES BEFORE DEPLOYMENT.");
    return out;
  }

  if (me && other) {
    if (me.position === 1 && me.lead > 0) {
      out.push(
        pick([
          `YOU HOLD POSITION #1 BY ${me.lead} POINTS. DO NOT GET COMFORTABLE.`,
          `${other.username.toUpperCase()} IS ${me.lead} POINTS BEHIND. THEY ARE PLOTTING.`,
          "LEADERSHIP SUITS YOU. THE COUNCIL REMAINS SKEPTICAL.",
        ]),
      );
    } else if (me.gap > 0) {
      out.push(
        pick([
          `YOUR CURRENT RANK IS UNDER REVIEW. DEFICIT: ${me.gap} POINTS.`,
          `${other.username.toUpperCase()} LEADS BY ${me.gap}. THIS IS NOT A DRILL.`,
          "THE OTHER OPERATIVE IS GAINING GROUND. RESPOND ACCORDINGLY.",
        ]),
      );
    } else {
      out.push("DEADLOCK DETECTED. THE COUNCIL DEMANDS A TIEBREAKER.");
    }

    if (other.today_response && !me.today_response && progress.phase === "active") {
      out.push(`${other.username.toUpperCase()} HAS ALREADY REPORTED IN. YOU HAVE NOT.`);
    }
    if (me.current_streak >= 3) {
      out.push(`STREAK OF ${me.current_streak} DAYS LOGGED. THE COUNCIL NODS SLIGHTLY.`);
    }
    if (other.current_streak > me.current_streak + 2) {
      out.push(`${other.username.toUpperCase()}'S STREAK IS LONGER THAN YOURS. EMBARRASSING.`);
    }
  }

  if (progress.phase === "active") {
    if (progress.daysRemaining <= 5) out.push(`ONLY ${progress.daysRemaining} DAYS REMAIN. FINISH WHAT YOU STARTED.`);
    else
      out.push(
        pick([
          `DAY ${pad2(progress.day)} OF ${progress.totalDays}. HISTORY IS WATCHING.`,
          "REMINDER: TOUCHING GRASS IS AN APPROVED ACTIVITY.",
          "GO OUTSIDE. CLIMB SOMETHING. THE COUNCIL INSISTS.",
          "COLD SHOWERS ARE NOT MANDATORY. BUT THEY ARE ENCOURAGED.",
          "YOUR DISCIPLINE HAS BEEN NOTED IN THE PERMANENT RECORD.",
        ]),
      );
  } else {
    out.push("THE OPERATION HAS CONCLUDED. THE ARCHIVE AWAITS YOUR REVIEW.");
  }
  return out;
}

/* ------------------------------------------------------------------ achievements */

/** Progress toward an achievement for display (current / target). */
export function achievementProgress(a: Achievement, p: PlayerStats, totalDays: number): { current: number; target: number } | null {
  switch (a.condition_type) {
    case "first_checkin":
      return { current: Math.min(p.successful_checkins, 1), target: 1 };
    case "streak":
      return { current: Math.min(p.max_streak, a.condition_value), target: a.condition_value };
    case "total_checkins":
      return { current: Math.min(p.successful_checkins, a.condition_value), target: a.condition_value };
    case "total_points":
      return { current: Math.max(0, Math.min(p.total_points, a.condition_value)), target: a.condition_value };
    case "achievement_count":
      return { current: Math.min(p.achievements_count, a.condition_value), target: a.condition_value };
    case "challenge_complete":
      return { current: Math.min(p.successful_checkins, totalDays), target: totalDays };
    case "daily_challenges":
      return { current: Math.min(p.challenges_completed, a.condition_value), target: a.condition_value };
    case "drops_viewed":
      return { current: Math.min(p.drops_viewed, a.condition_value), target: a.condition_value };
    default:
      return null;
  }
}

export const CONDITION_LABELS: Record<Achievement["condition_type"], string> = {
  first_checkin: "First successful check-in",
  streak: "Consecutive successful check-ins",
  total_checkins: "Total successful check-ins",
  night_owl: "Late-night check-ins",
  early_bird: "Early-morning check-ins",
  total_points: "Total points",
  achievement_count: "Achievements unlocked",
  challenge_complete: "Every day of the challenge",
  daily_challenges: "Daily challenges completed",
  drops_viewed: "Daily drops opened",
  manual: "Awarded by command",
};

export function initials(name: string) {
  const clean = name.replace(/[^A-Za-z0-9]/g, " ").trim();
  const parts = clean.split(/\s+/).filter(Boolean);
  if (parts.length >= 2) return (parts[0][0] + parts[1][0]).toUpperCase();
  return (clean.slice(0, 2) || "??").toUpperCase();
}
