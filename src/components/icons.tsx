import {
  Award, Brain, Camera, Coffee, Crosshair, Crown, Dumbbell, Eye, Flame, Gem, Ghost, Heart, Medal, Moon,
  Mountain, Rocket, Shield, Skull, Snowflake, Sparkles, Star, Sunrise, Swords, Target, Trophy, Zap,
  type LucideIcon,
} from "lucide-react";

/** Icons an achievement can use (stored by name in the database). */
export const ACHIEVEMENT_ICONS: Record<string, LucideIcon> = {
  crosshair: Crosshair,
  flame: Flame,
  shield: Shield,
  swords: Swords,
  gem: Gem,
  moon: Moon,
  sunrise: Sunrise,
  zap: Zap,
  medal: Medal,
  crown: Crown,
  eye: Eye,
  target: Target,
  trophy: Trophy,
  star: Star,
  skull: Skull,
  rocket: Rocket,
  brain: Brain,
  dumbbell: Dumbbell,
  mountain: Mountain,
  camera: Camera,
  heart: Heart,
  coffee: Coffee,
  snowflake: Snowflake,
  ghost: Ghost,
  sparkles: Sparkles,
  award: Award,
};

export function AchievementIcon({ name, className }: { name: string; className?: string }) {
  const Icon = ACHIEVEMENT_ICONS[name] ?? Trophy;
  return <Icon className={className} aria-hidden />;
}
