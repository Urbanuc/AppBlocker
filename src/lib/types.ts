export type Role = "admin" | "player";
export type CheckinResponse = "completed" | "standing" | "skip";

export interface Profile {
  id: string;
  username: string;
  avatar_url: string | null;
  role: Role;
  player_title: string;
  last_seen_at: string | null;
  created_at: string;
}

export interface PlayerStats {
  id: string;
  username: string;
  avatar_url: string | null;
  role: Role;
  player_title: string;
  last_seen_at: string | null;
  created_at: string;
  total_points: number;
  successful_checkins: number;
  skipped_checkins: number;
  current_streak: number;
  max_streak: number;
  achievements_count: number;
  challenges_completed: number;
  drops_viewed: number;
  today_response: CheckinResponse | null;
  yesterday_response: CheckinResponse | null;
  /** signed avatar URL, added server-side */
  avatar_signed?: string | null;
}

export interface ChallengeSettings {
  id: number;
  name: string;
  start_date: string;
  end_date: string;
  timezone: string;
  is_active: boolean;
  night_owl_start_hour: number;
  night_owl_end_hour: number;
  early_bird_hour: number;
  updated_at: string;
}

export interface PointRule {
  key: string;
  kind: "daily_checkin" | "streak" | "full_challenge" | "daily_challenge";
  label: string;
  amount: number;
  threshold: number | null;
  is_active: boolean;
}

export interface DailyDrop {
  id: string;
  title: string;
  caption: string;
  image_url: string | null;
  publication_date: string;
  is_published: boolean;
  created_by: string | null;
  created_at: string;
  updated_at: string;
  image_signed?: string | null;
}

export interface DailyCheckin {
  id: string;
  user_id: string;
  challenge_date: string;
  response: CheckinResponse;
  revision: number;
  created_at: string;
  updated_at: string;
}

export interface CheckinAudit {
  id: number;
  checkin_id: string;
  user_id: string;
  challenge_date: string;
  old_response: CheckinResponse | null;
  new_response: CheckinResponse;
  reason: string | null;
  changed_by: string | null;
  changed_at: string;
}

export interface PointTransaction {
  id: number;
  user_id: string;
  amount: number;
  reason: string;
  source: "checkin" | "streak" | "full_challenge" | "achievement" | "daily_challenge" | "bonus";
  ref: string | null;
  awarded_by: string | null;
  created_at: string;
}

export type ConditionType =
  | "first_checkin"
  | "streak"
  | "total_checkins"
  | "night_owl"
  | "early_bird"
  | "total_points"
  | "achievement_count"
  | "challenge_complete"
  | "daily_challenges"
  | "drops_viewed"
  | "manual";

export interface Achievement {
  id: string;
  code: string;
  name: string;
  description: string;
  icon: string;
  points_reward: number;
  condition_type: ConditionType;
  condition_value: number;
  is_active: boolean;
  sort_order: number;
}

export interface UserAchievement {
  id: string;
  user_id: string;
  achievement_id: string;
  unlocked_at: string;
  awarded_by: string | null;
}

export interface DailyChallenge {
  id: string;
  title: string;
  description: string;
  challenge_date: string;
  image_url: string | null;
  is_published: boolean;
  created_by: string | null;
  created_at: string;
  image_signed?: string | null;
}

export interface ChallengeCompletion {
  id: string;
  challenge_id: string;
  user_id: string;
  response: string;
  completed_at: string;
}

export interface AppNotification {
  id: string;
  user_id: string;
  kind: "drop" | "points" | "achievement" | "lead" | "countdown" | "challenge" | "bonus" | "council" | "info";
  title: string;
  message: string;
  link: string | null;
  is_read: boolean;
  created_at: string;
}

export interface UnlockedAchievementSummary {
  id: string;
  name: string;
  description: string;
  icon: string;
  points_reward: number;
}

export interface RpcSummary {
  points_delta: number;
  new_achievements: UnlockedAchievementSummary[];
}

export interface ActionResult<T = undefined> {
  ok: boolean;
  message: string;
  data?: T;
}
