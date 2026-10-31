import { Archive, Award, Bell, ChartColumn, LayoutDashboard, ListChecks, Package, Trophy, User, type LucideIcon } from "lucide-react";

export interface NavItem {
  href: string;
  label: string;
  icon: LucideIcon;
  /** compact label for the mobile bottom bar */
  short?: string;
}

/** Bottom-bar destinations (mobile) and the top of the sidebar. */
export const PRIMARY_LINKS: NavItem[] = [
  { href: "/", label: "Dashboard", short: "Base", icon: LayoutDashboard },
  { href: "/drop", label: "Daily Drop", short: "Drop", icon: Package },
  { href: "/leaderboard", label: "Leaderboard", short: "Ranks", icon: Trophy },
  { href: "/achievements", label: "Achievements", short: "Badges", icon: Award },
  { href: "/profile", label: "Profile", icon: User },
];

export const SECONDARY_LINKS: NavItem[] = [
  { href: "/challenges", label: "Challenges", icon: ListChecks },
  { href: "/stats", label: "Statistics", icon: ChartColumn },
  { href: "/archive", label: "Archive", icon: Archive },
  { href: "/notifications", label: "Notifications", icon: Bell },
];
