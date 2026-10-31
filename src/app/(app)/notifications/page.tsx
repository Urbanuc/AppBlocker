import type { Metadata } from "next";
import { BrowserNotificationToggle, NotificationList } from "@/components/notifications/NotificationList";
import { PageTitle } from "@/components/ui/primitives";
import { requireMember } from "@/lib/data";
import type { AppNotification } from "@/lib/types";

export const metadata: Metadata = { title: "Notifications" };

export default async function NotificationsPage() {
  const { supabase } = await requireMember();
  const { data } = await supabase.from("notifications").select("*").order("created_at", { ascending: false }).limit(100);
  return (
    <div className="space-y-5">
      <PageTitle kicker="Comms center" title="Notifications" />
      <BrowserNotificationToggle />
      <NotificationList items={(data ?? []) as AppNotification[]} />
    </div>
  );
}
