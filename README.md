# NNN CONTROL

A private, invite-only command center for exactly **two operatives** taking on No Nut November.
Part military ops room, part stats dashboard, part meme site, part achievement grind.

- **Next.js 16** (App Router, Server Actions, `proxy.ts`) · **TypeScript** · **Tailwind CSS v4**
- **Supabase**: Auth, PostgreSQL + Row Level Security, Realtime (postgres changes + presence), Storage
- **Framer Motion** animations · **Lucide** icons · mobile-first (bottom nav on phones, sidebar on desktop)

---

## Features

| Area | What it does |
|---|---|
| **Dashboard** | Operation status card (DAY XX/30, days remaining, group survival %, status message), today's orders, both player cards (points, streak, days, badges, rank, survival status, online dot), live leaderboard, the latest ledger entries, **The Council** feed |
| **Daily Drop** | Admin uploads one image + title + caption per day (publish now, schedule for a later date, or save as a draft). The other player has to **open** the drop before reporting in. History of all previous drops |
| **Check-ins** | `CHALLENGE COMPLETED` · `STILL STANDING` · `SKIP TODAY`. One per day, stored with its timestamp. Changing it is possible for today only, needs a reason, is capped at 2 changes and always writes an **audit record** that both players can see |
| **Points** | Calculated **only in the database**: +10 per check-in, +30 for a 7-day streak, +60 for a 14-day streak, +150 for completing the whole challenge, +5 per daily challenge, plus achievement rewards. Every point is a row in an append-only ledger. The admin can award bonus points or penalties, and each one needs a reason. Rules can be edited in Command |
| **Achievements** | 12 achievements are seeded (FIRST BLOOD, THREE-DAY STREAK, ONE WEEK WARRIOR, TWO WEEK LEGEND, UNBREAKABLE, NIGHT OWL, EARLY BIRD, THE GRINDER, COLLECTOR, FINAL BOSS, THE SPECTATOR, SIDE QUESTER). Locked ones are grayscale with a progress bar; unlocked ones glow. An animated pop-up appears when you unlock one. The admin can create, edit, deactivate and grant achievements by hand |
| **Daily challenges** | Optional side quests (title, description, date, optional image) with a short text response. There are quick templates for the admin |
| **Leaderboard** | Rows animate when the order changes, with ranks such as SUPREME OPERATIVE, ELITE SURVIVOR, NOVEMBER VETERAN and UNDER OBSERVATION, the point gap, a head-to-head comparison and the full transaction ledger |
| **Notifications** | In-app notification centre: unread badge, history, mark read, mark all read, clear. Covers new drops and challenges, a friend earning points, achievements, losing or taking the lead, and the "only 5/3/1 days remain" countdown. **Browser notifications** only start after you turn them on (permission prompt) |
| **Statistics** | Group totals, a participation grid per day and player, a cumulative points chart (hover crosshair + table view) and a file per operative |
| **November Archive** | Final standings, the champion, achievements, individual stats and end-of-season awards (shown as *provisional* until the challenge ends) |
| **Profile** | Change your username, upload an avatar, pick a player title, see your point and check-in history |
| **Command (admin)** | Overview + invite generator, drops, challenges, points (bonus, rules, history), achievements, settings (start/end date, timezone, pause, night-owl / early-bird hours), check-in history and audit log |

> **Content policy:** the Daily Drop is for memes and harmless, non-explicit motivation. There is no feature for sharing explicit content, and points measure taking part in the challenge, not proof of anyone's private behaviour.

---

## Security model

- **Invite-only, exactly two accounts — enforced by PostgreSQL.** A trigger on `auth.users` rejects any signup that doesn't have a valid, unused, unexpired invite (stored as a SHA-256 hash). It also rejects any signup once two profiles exist. The first invite comes from SQL (`create_bootstrap_invite()`) and makes that account the admin. A unique partial index allows only one admin.
- **Server-side points.** Clients cannot insert or update `point_transactions`, `daily_checkins`, `user_achievements` or `checkin_audit`: they get **no** write grants on those tables. All changes go through `SECURITY DEFINER` functions (`submit_checkin`, `change_checkin`, `complete_daily_challenge`, …). These validate the input, apply the challenge window and the drop-viewing rule, and reconcile the ledger **idempotently** (an advisory lock per user plus a reference per award, so a reward can never be paid twice).
- **Row Level Security on every table.** Group data can only be read by the two members. Notifications are private to their owner. Scheduled or draft drops and challenges, *and their image files*, are hidden from the non-admin until they go live. Only the admin can publish content, change settings or rules, or award points.
- **Column-level grants.** A player can update only their own `username`, `avatar_url`, `player_title` and `last_seen_at`. They can never touch their `role`.
- **Rate limiting.** Check-ins, amendments, challenge completions, renames, invites and bonuses are limited inside PostgreSQL (`check_rate_limit`). Login and registration are limited per IP in the server actions, on top of Supabase Auth's own limits.
- **Uploads.** Images must be PNG, JPEG, WEBP or GIF and at most 5 MB. The file signature (magic bytes) must match the declared type. Files get random names, go into a **private** bucket (storage RLS: drops and challenges are admin-only, avatars only in your own folder) and are served through short-lived signed URLs.
- **Input validation** with Zod in every Server Action, plus `CHECK` constraints in the database.
- **No service-role key anywhere.** The app only uses the public publishable/anon key with the user's session. Authorization never depends on frontend checks.

---

## Setup

### 1. Create the Supabase project

1. Create a project at [supabase.com](https://supabase.com).
2. Open **SQL Editor**, paste the whole contents of
   [`supabase/migrations/20261031000000_nnn_control_schema.sql`](supabase/migrations/20261031000000_nnn_control_schema.sql) and run it.
   It creates the tables, functions, RLS policies, realtime publication, seed data (rules, achievements, a challenge window of 1–30 November in `Europe/Ljubljana`) and the private `nnn-media` storage bucket.
   *(With the Supabase CLI you can run `supabase link` followed by `supabase db push` instead.)*
3. Still in the SQL Editor, generate the **administrator invite**:
   ```sql
   select public.create_bootstrap_invite();
   ```
   Copy the code it returns (`NNN-XXXXXXXXXXXX`). It is valid for 30 days and can be used once.

### 2. Auth settings

**Authentication → Sign In / Providers → Email**

- Keep **Email** enabled and **Allow new users to sign up = ON**. The database trigger is what enforces the invites.
- **Confirm email:** either works.
  - If it is **on**, set **Authentication → URL Configuration → Site URL** to your app URL.
  - Also add `https://<your-domain>/auth/callback` (and `http://localhost:3000/auth/callback` for development) to **Redirect URLs**.

### 3. Environment variables

```bash
cp .env.example .env.local
```

Fill in `NEXT_PUBLIC_SUPABASE_URL` and `NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY` from **Project Settings → API**. You can also use the legacy `NEXT_PUBLIC_SUPABASE_ANON_KEY` instead. Do **not** add the service-role key.

If these variables are missing, the app shows a `/setup` screen with these steps instead of crashing.

### 4. Run it

```bash
npm install
npm run dev        # http://localhost:3000
```

1. Open `/register`, enter the bootstrap invite, a username, your email and a password. You are now the **admin**.
2. Go to **Command → Overview → Generate invite code** and send that one-time code to your friend. Only a hash is stored, so copy the code when it appears.
3. Your friend registers at `/register`. After that the group is full and every further signup is rejected by the database.
4. Upload drops and challenges in **Command**. Both of you report in every day on **Daily Drop**.

### 5. Deploy (Vercel)

1. Import the repository in Vercel. The framework (Next.js) is detected automatically.
2. Add the two `NEXT_PUBLIC_SUPABASE_*` environment variables.
3. Deploy, then add `https://<your-app>.vercel.app/auth/callback` to Supabase's Redirect URLs and set the Site URL.

Any Node host that runs `npm run build && npm start` works too.

---

## Configuration

Everything below is in **Command** (admin only):

- **Settings:** operation name, start and end date (up to 93 days), IANA timezone (decides what "today" means for both players), pause or resume, the night-owl window (default 23:00–04:00) and the early-bird hour (default 08:00). Changing the window re-checks both ledgers, and any reversal is shown as its own transaction.
- **Point rules:** labels, amounts, streak thresholds and on/off switches. New awards use the new values. Points already earned stay unless the condition stops being true (for example, a check-in is changed to a skip).
- **Achievements:** name, description, icon, reward, condition (`streak`, `total_checkins`, `total_points`, `achievement_count`, `night_owl`, `early_bird`, `daily_challenges`, `drops_viewed`, `challenge_complete`, `manual`), condition value and active flag.

---

## How it works

```
src/
  proxy.ts                      session refresh + route gating (Next 16 "proxy", formerly middleware)
  app/
    (auth)/login, register      invite-only enlistment
    (app)/layout.tsx            loads context, runs sync_my_state(), mounts realtime + nav
    (app)/page.tsx              dashboard
    (app)/drop                  daily drop + check-in + history
    (app)/leaderboard, achievements, challenges, stats, archive, notifications, profile
    (app)/admin                 command panel (tabs)
    actions/                    server actions (auth, game, profile, admin) — validated with Zod
    auth/callback               email-confirmation handler
  components/                   UI (shell, dashboard, drop, admin, …) + primitives
  lib/
    data.ts                     per-request app context (React cache)
    game.ts                     pure logic: progress, ranks, status copy, Council templates
    stats.ts, media.ts, upload.ts, validation.ts, errors.ts
supabase/
  migrations/…schema.sql        the whole backend
  tests/                        SQL test-suite (runs on plain PostgreSQL)
e2e/                            two-browser end-to-end harness (test only)
```

- **Realtime sync.** Each client subscribes to `postgres_changes` (RLS-filtered) on the ledger, check-ins, achievements, drops, challenges and settings, and calls `router.refresh()` when something changes. So when one player earns points, the other player's leaderboard, cards and notifications update straight away, and rank changes animate.
  - Online status uses Realtime **Presence**.
  - Your own new notifications and achievements arrive as toasts and as the unlock pop-up.
  - Profile heartbeats are throttled and don't trigger refreshes, to avoid render loops.
- **`sync_my_state()`** runs when the app loads. It reconciles rewards, creates time-based notifications (new drop is live, "only N days remain") and updates "last seen". It is idempotent.
- **The Council** builds its messages from fixed templates (no AI API needed). They are picked deterministically per day and player.

---

## Testing

**Database test-suite** (needs a local PostgreSQL; Supabase's `auth` and `storage` schemas are stubbed):

```bash
supabase/tests/run_tests.sh
```

It covers:
- invite-only signup, the two-account cap and the single admin
- anonymous and non-member lockout
- RLS on every write path and blocked privilege escalation (`role`, ledger inserts)
- the rule that a drop must be viewed before checking in
- duplicate check-in prevention, amendments with an audit trail, point reversal and the amendment cap
- streak bonuses and cascading achievements (THE GRINDER → COLLECTOR)
- idempotent sync, bonus and lead-change notifications
- daily challenges and storage policies, including hidden scheduled images
- the challenge window and timezone validation

**Two-player end-to-end run.** This drives two real browsers (an admin on desktop and a player on mobile) through registration, invites, the drop upload, the drop gate, check-ins, amendments, the live cross-player update, bonuses, challenges, notifications and every page. It checks for console errors and for horizontal overflow on mobile.

It runs against `e2e/gateway`, a small **test-only** server. That server speaks the parts of the Supabase Auth, REST, Storage and Realtime protocols the app uses, on top of a local PostgreSQL, so the real migration, RLS policies, triggers and RPCs are exercised.

```bash
(cd e2e/gateway && npm install && ./reset.sh)          # prints a bootstrap invite code
(cd e2e/gateway && PGUSER=$USER node server.mjs) &     # gateway on :54321
NEXT_PUBLIC_SUPABASE_URL=http://localhost:54321 \
NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY=local.e2e.key-not-a-secret npm run dev &
node e2e/two-player.cjs <bootstrap-code>               # screenshots land in e2e/shots/
```

The gateway does not apply RLS to realtime events and is **not** a substitute for Supabase in production.

---

## Notes and limitations

- **Browser notifications** only work while NNN CONTROL is open, for example in a background tab or an installed PWA window. Notifications with the app fully closed would need Web Push (VAPID keys plus a server sender); that is not included.
- The presence channel only shares user IDs and usernames. Turn on Realtime *private channels* if you want presence locked to authenticated members too.
- Points measure taking part in the challenge, not anyone's personal behaviour. It's a game between friends. Be nice.
