-- =============================================================================
-- NNN CONTROL — core schema
-- Private two-player challenge tracker.
--
-- Design principles
--   * Exactly two accounts, invite-only, enforced in the database.
--   * Points / achievements / streaks are computed ONLY inside SECURITY DEFINER
--     functions. Clients can never write to point_transactions,
--     user_achievements, daily_checkins or checkin_audit directly.
--   * Every check-in submission or change produces an audit row.
--   * All tables use Row Level Security; group membership == having a profile.
-- =============================================================================

create schema if not exists extensions;
create extension if not exists pgcrypto with schema extensions;

-- -----------------------------------------------------------------------------
-- Tables
-- -----------------------------------------------------------------------------

create table public.profiles (
  id            uuid primary key references auth.users (id) on delete cascade,
  username      text not null check (username ~ '^[A-Za-z0-9_-]{3,20}$'),
  avatar_url    text,
  role          text not null default 'player' check (role in ('admin', 'player')),
  player_title  text not null default 'RECRUIT' check (player_title in (
                  'RECRUIT', 'OPERATIVE', 'THE MONK', 'IRON WILL', 'NOVEMBER GHOST',
                  'CERTIFIED SURVIVOR', 'MEME LORD', 'THE STOIC', 'FIELD COMMANDER',
                  'SILENT GUARDIAN', 'DISCIPLINE DEALER', 'CHIEF OF VIBES')),
  last_seen_at  timestamptz,
  created_at    timestamptz not null default now(),
  -- avatars must live in the owner's private folder
  constraint profiles_avatar_path check (
    avatar_url is null or avatar_url like 'avatars/' || id::text || '/%'
  )
);
create unique index profiles_username_lower_key on public.profiles (lower(username));
-- only ever one administrator
create unique index profiles_single_admin on public.profiles (role) where role = 'admin';

create table public.invites (
  code_hash   text primary key,
  role        text not null default 'player' check (role in ('admin', 'player')),
  created_by  uuid references public.profiles (id) on delete set null,
  created_at  timestamptz not null default now(),
  expires_at  timestamptz not null default now() + interval '7 days',
  used_by     uuid references auth.users (id) on delete set null,
  used_at     timestamptz
);

create table public.challenge_settings (
  id                    smallint primary key default 1 check (id = 1),
  name                  text not null default 'OPERATION: NOVEMBER' check (char_length(name) between 3 and 40),
  start_date            date not null,
  end_date              date not null,
  timezone              text not null default 'Europe/Ljubljana',
  is_active             boolean not null default true,
  night_owl_start_hour  smallint not null default 23 check (night_owl_start_hour between 0 and 23),
  night_owl_end_hour    smallint not null default 4  check (night_owl_end_hour between 0 and 23),
  early_bird_hour       smallint not null default 8  check (early_bird_hour between 1 and 23),
  updated_at            timestamptz not null default now(),
  constraint challenge_settings_dates check (end_date >= start_date and end_date - start_date <= 92)
);

create table public.point_rules (
  key         text primary key,
  kind        text not null check (kind in ('daily_checkin', 'streak', 'full_challenge', 'daily_challenge')),
  label       text not null check (char_length(label) between 1 and 60),
  amount      integer not null check (amount between 0 and 1000),
  threshold   integer check (threshold is null or threshold between 1 and 92),
  is_active   boolean not null default true,
  updated_at  timestamptz not null default now(),
  constraint point_rules_streak_threshold check (kind <> 'streak' or threshold is not null)
);

create table public.daily_drops (
  id                uuid primary key default gen_random_uuid(),
  title             text not null check (char_length(title) between 1 and 80),
  caption           text not null default '' check (char_length(caption) <= 500),
  image_url         text check (image_url is null or image_url like 'drops/%'),
  publication_date  date not null unique,
  is_published      boolean not null default false,
  created_by        uuid references public.profiles (id) on delete set null default auth.uid(),
  created_at        timestamptz not null default now(),
  updated_at        timestamptz not null default now()
);
create index daily_drops_pub_idx on public.daily_drops (publication_date desc);

create table public.drop_views (
  user_id    uuid not null references public.profiles (id) on delete cascade,
  drop_id    uuid not null references public.daily_drops (id) on delete cascade,
  viewed_at  timestamptz not null default now(),
  primary key (user_id, drop_id)
);

create table public.daily_checkins (
  id              uuid primary key default gen_random_uuid(),
  user_id         uuid not null references public.profiles (id) on delete cascade,
  challenge_date  date not null,
  response        text not null check (response in ('completed', 'standing', 'skip')),
  revision        integer not null default 1,
  created_at      timestamptz not null default now(),
  updated_at      timestamptz not null default now(),
  unique (user_id, challenge_date)
);
create index daily_checkins_date_idx on public.daily_checkins (challenge_date);

create table public.checkin_audit (
  id              bigint generated always as identity primary key,
  checkin_id      uuid not null references public.daily_checkins (id) on delete cascade,
  user_id         uuid not null references public.profiles (id) on delete cascade,
  challenge_date  date not null,
  old_response    text,
  new_response    text not null,
  reason          text,
  changed_by      uuid,
  changed_at      timestamptz not null default now()
);
create index checkin_audit_user_idx on public.checkin_audit (user_id, changed_at desc);

create table public.point_transactions (
  id          bigint generated always as identity primary key,
  user_id     uuid not null references public.profiles (id) on delete cascade,
  amount      integer not null check (amount <> 0 and amount between -2000 and 2000),
  reason      text not null check (char_length(reason) between 1 and 200),
  source      text not null check (source in ('checkin', 'streak', 'full_challenge', 'achievement', 'daily_challenge', 'bonus')),
  ref         text,
  awarded_by  uuid references public.profiles (id) on delete set null,
  created_at  timestamptz not null default now()
);
create index point_transactions_user_ref_idx on public.point_transactions (user_id, ref);
create index point_transactions_user_time_idx on public.point_transactions (user_id, created_at);

create table public.achievements (
  id               uuid primary key default gen_random_uuid(),
  code             text not null unique check (code ~ '^[a-z0-9_]{2,40}$'),
  name             text not null check (char_length(name) between 1 and 40),
  description      text not null check (char_length(description) between 1 and 200),
  icon             text not null default 'trophy' check (icon ~ '^[a-z0-9-]{2,40}$'),
  points_reward    integer not null default 0 check (points_reward between 0 and 1000),
  condition_type   text not null check (condition_type in (
                     'first_checkin', 'streak', 'total_checkins', 'night_owl', 'early_bird',
                     'total_points', 'achievement_count', 'challenge_complete',
                     'daily_challenges', 'drops_viewed', 'manual')),
  condition_value  integer not null default 1 check (condition_value between 0 and 100000),
  is_active        boolean not null default true,
  sort_order       integer not null default 100,
  created_at       timestamptz not null default now()
);

create table public.user_achievements (
  id              uuid primary key default gen_random_uuid(),
  user_id         uuid not null references public.profiles (id) on delete cascade,
  achievement_id  uuid not null references public.achievements (id) on delete restrict,
  unlocked_at     timestamptz not null default now(),
  awarded_by      uuid references public.profiles (id) on delete set null,
  unique (user_id, achievement_id)
);

create table public.daily_challenges (
  id              uuid primary key default gen_random_uuid(),
  title           text not null check (char_length(title) between 1 and 80),
  description     text not null default '' check (char_length(description) <= 500),
  challenge_date  date not null,
  image_url       text check (image_url is null or image_url like 'challenges/%'),
  is_published    boolean not null default true,
  created_by      uuid references public.profiles (id) on delete set null default auth.uid(),
  created_at      timestamptz not null default now()
);
create index daily_challenges_date_idx on public.daily_challenges (challenge_date desc);

create table public.challenge_completions (
  id            uuid primary key default gen_random_uuid(),
  challenge_id  uuid not null references public.daily_challenges (id) on delete cascade,
  user_id       uuid not null references public.profiles (id) on delete cascade,
  response      text not null default '' check (char_length(response) <= 280),
  completed_at  timestamptz not null default now(),
  unique (challenge_id, user_id)
);

create table public.notifications (
  id          uuid primary key default gen_random_uuid(),
  user_id     uuid not null references public.profiles (id) on delete cascade,
  kind        text not null default 'info' check (kind in ('drop', 'points', 'achievement', 'lead', 'countdown', 'challenge', 'bonus', 'council', 'info')),
  title       text not null check (char_length(title) between 1 and 120),
  message     text not null default '' check (char_length(message) <= 300),
  link        text check (link is null or link ~ '^/[A-Za-z0-9/_-]*$'),
  is_read     boolean not null default false,
  dedupe_key  text,
  created_at  timestamptz not null default now(),
  unique (user_id, dedupe_key)
);
create index notifications_user_time_idx on public.notifications (user_id, created_at desc);

create table public.rate_limit_events (
  id          bigint generated always as identity primary key,
  user_id     uuid not null,
  action      text not null,
  created_at  timestamptz not null default now()
);
create index rate_limit_events_idx on public.rate_limit_events (user_id, action, created_at);

-- -----------------------------------------------------------------------------
-- Helper functions
-- -----------------------------------------------------------------------------

create or replace function public.is_member()
returns boolean language sql stable security definer set search_path = public, pg_temp as $$
  select exists (select 1 from public.profiles where id = auth.uid());
$$;

create or replace function public.is_admin()
returns boolean language sql stable security definer set search_path = public, pg_temp as $$
  select exists (select 1 from public.profiles where id = auth.uid() and role = 'admin');
$$;

-- The current date in the challenge's timezone ("today" for check-ins).
create or replace function public.current_challenge_date()
returns date language sql stable security definer set search_path = public, pg_temp as $$
  select (now() at time zone coalesce((select timezone from public.challenge_settings where id = 1), 'UTC'))::date;
$$;

create or replace function public.touch_updated_at()
returns trigger language plpgsql set search_path = public, pg_temp as $$
begin
  new.updated_at := now();
  return new;
end $$;

create or replace function public.validate_settings()
returns trigger language plpgsql set search_path = public, pg_temp as $$
begin
  -- raises "time zone ... not recognized" for invalid zones
  perform now() at time zone new.timezone;
  new.updated_at := now();
  return new;
end $$;

-- Throws NNN_RATE_LIMITED when the caller exceeded p_max actions in p_window.
create or replace function public.check_rate_limit(p_user uuid, p_action text, p_max integer, p_window interval)
returns void language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_count integer;
begin
  delete from public.rate_limit_events
   where user_id = p_user and action = p_action and created_at < now() - greatest(p_window, interval '1 day');
  select count(*) into v_count from public.rate_limit_events
   where user_id = p_user and action = p_action and created_at > clock_timestamp() - p_window;
  if v_count >= p_max then
    raise exception 'NNN_RATE_LIMITED' using hint = 'Too many requests. The Council demands patience.';
  end if;
  insert into public.rate_limit_events (user_id, action, created_at) values (p_user, p_action, clock_timestamp());
end $$;

create or replace function public.hash_invite(p_code text)
returns text language sql immutable set search_path = public, pg_temp as $$
  select encode(extensions.digest(upper(regexp_replace(coalesce(p_code, ''), '\s', '', 'g')), 'sha256'), 'hex');
$$;

-- Insert a notification (idempotent when a dedupe key is given).
create or replace function public._notify(p_user uuid, p_kind text, p_title text, p_message text, p_link text, p_dedupe text)
returns void language plpgsql security definer set search_path = public, pg_temp as $$
begin
  insert into public.notifications (user_id, kind, title, message, link, dedupe_key)
  values (p_user, p_kind, left(p_title, 120), left(coalesce(p_message, ''), 300), p_link, p_dedupe)
  on conflict (user_id, dedupe_key) do nothing;
end $$;

-- -----------------------------------------------------------------------------
-- Statistics
-- -----------------------------------------------------------------------------

-- Current + best streak of successful (completed / standing) check-ins.
create or replace function public.user_streaks(p_user uuid, p_today date)
returns table (current_streak integer, max_streak integer)
language sql stable security definer set search_path = public, pg_temp as $$
  with s as (
    select c.challenge_date as d
      from public.daily_checkins c, public.challenge_settings cs
     where c.user_id = p_user and cs.id = 1
       and c.response in ('completed', 'standing')
       and c.challenge_date between cs.start_date and least(cs.end_date, p_today)
  ), g as (
    select d, d - (row_number() over (order by d))::integer as grp from s
  ), islands as (
    select max(d) as en, count(*)::integer as len from g group by grp
  )
  select
    coalesce((select len from islands
               where en = p_today
                  or (en = p_today - 1 and not exists (
                        select 1 from public.daily_checkins x
                         where x.user_id = p_user and x.challenge_date = p_today and x.response = 'skip')))
             , 0) as current_streak,
    coalesce((select max(len) from islands), 0) as max_streak;
$$;

-- Aggregated stats for every operative. Members only.
create or replace function public.get_player_stats()
returns table (
  id uuid, username text, avatar_url text, role text, player_title text, last_seen_at timestamptz,
  created_at timestamptz, total_points integer, successful_checkins integer, skipped_checkins integer,
  current_streak integer, max_streak integer, achievements_count integer, challenges_completed integer,
  drops_viewed integer, today_response text, yesterday_response text
)
language plpgsql stable security definer set search_path = public, pg_temp as $$
declare
  v_today date := public.current_challenge_date();
begin
  if not public.is_member() then
    raise exception 'NNN_NOT_MEMBER';
  end if;
  return query
  select p.id, p.username, p.avatar_url, p.role, p.player_title, p.last_seen_at, p.created_at,
         coalesce((select sum(t.amount) from public.point_transactions t where t.user_id = p.id), 0)::integer,
         (select count(*) from public.daily_checkins c where c.user_id = p.id and c.response in ('completed', 'standing'))::integer,
         (select count(*) from public.daily_checkins c where c.user_id = p.id and c.response = 'skip')::integer,
         st.current_streak, st.max_streak,
         (select count(*) from public.user_achievements ua where ua.user_id = p.id)::integer,
         (select count(*) from public.challenge_completions cc where cc.user_id = p.id)::integer,
         (select count(*) from public.drop_views dv where dv.user_id = p.id)::integer,
         (select c.response from public.daily_checkins c where c.user_id = p.id and c.challenge_date = v_today),
         (select c.response from public.daily_checkins c where c.user_id = p.id and c.challenge_date = v_today - 1)
    from public.profiles p
    cross join lateral public.user_streaks(p.id, v_today) st
   order by p.created_at;
end $$;

-- -----------------------------------------------------------------------------
-- Points engine (internal — never exposed to clients)
-- -----------------------------------------------------------------------------

-- Idempotently brings the ledger for one reference into the desired state.
--   met = condition satisfied. Awards are paid once at the current rate and
--   reversed (with a visible transaction) if the condition stops being true.
create or replace function public._award(p_user uuid, p_source text, p_ref text, p_met boolean, p_amount integer, p_reason text)
returns integer language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_net integer;
  v_desired integer;
  v_delta integer;
begin
  select coalesce(sum(amount), 0) into v_net from public.point_transactions where user_id = p_user and ref = p_ref;
  if p_met then
    v_desired := case when v_net > 0 then v_net else coalesce(p_amount, 0) end;
  else
    v_desired := 0;
  end if;
  v_delta := v_desired - v_net;
  if v_delta <> 0 then
    insert into public.point_transactions (user_id, amount, reason, source, ref)
    values (p_user, v_delta, case when v_delta > 0 then p_reason else 'REVERSED: ' || p_reason end, p_source, p_ref);
  end if;
  return v_delta;
end $$;

create or replace function public._achievement_met(p_user uuid, a public.achievements)
returns boolean language plpgsql stable security definer set search_path = public, pg_temp as $$
declare
  s public.challenge_settings;
  v_today date := public.current_challenge_date();
  v_val integer;
begin
  select * into s from public.challenge_settings where id = 1;
  case a.condition_type
    when 'first_checkin' then
      select count(*) into v_val from public.daily_checkins where user_id = p_user and response in ('completed', 'standing');
      return v_val >= 1;
    when 'total_checkins' then
      select count(*) into v_val from public.daily_checkins where user_id = p_user and response in ('completed', 'standing');
      return v_val >= a.condition_value;
    when 'streak' then
      select max_streak into v_val from public.user_streaks(p_user, v_today);
      return v_val >= a.condition_value;
    when 'night_owl' then
      select count(*) into v_val from public.daily_checkins
       where user_id = p_user
         and (case when s.night_owl_start_hour > s.night_owl_end_hour
                   then extract(hour from created_at at time zone s.timezone) >= s.night_owl_start_hour
                     or extract(hour from created_at at time zone s.timezone) <  s.night_owl_end_hour
                   else extract(hour from created_at at time zone s.timezone) >= s.night_owl_start_hour
                    and extract(hour from created_at at time zone s.timezone) <  s.night_owl_end_hour
              end);
      return v_val >= greatest(a.condition_value, 1);
    when 'early_bird' then
      select count(*) into v_val from public.daily_checkins
       where user_id = p_user and extract(hour from created_at at time zone s.timezone) < s.early_bird_hour;
      return v_val >= greatest(a.condition_value, 1);
    when 'total_points' then
      select coalesce(sum(amount), 0) into v_val from public.point_transactions where user_id = p_user;
      return v_val >= a.condition_value;
    when 'achievement_count' then
      select count(*) into v_val from public.user_achievements where user_id = p_user;
      return v_val >= a.condition_value;
    when 'challenge_complete' then
      select count(*) into v_val from public.daily_checkins
       where user_id = p_user and response in ('completed', 'standing')
         and challenge_date between s.start_date and s.end_date;
      return v_val >= (s.end_date - s.start_date + 1);
    when 'daily_challenges' then
      select count(*) into v_val from public.challenge_completions where user_id = p_user;
      return v_val >= a.condition_value;
    when 'drops_viewed' then
      select count(*) into v_val from public.drop_views where user_id = p_user;
      return v_val >= a.condition_value;
    else
      return false;
  end case;
end $$;

-- Recomputes every automatic reward for one user. Safe to call repeatedly.
create or replace function public._reconcile_user(p_user uuid)
returns void language plpgsql security definer set search_path = public, pg_temp as $$
declare
  s public.challenge_settings;
  r public.point_rules;
  c record;
  a public.achievements;
  v_max_streak integer;
  v_success integer;
  v_new integer;
  v_guard integer := 0;
begin
  if not exists (select 1 from public.profiles where id = p_user) then
    return;
  end if;
  perform pg_advisory_xact_lock(hashtextextended('nnn_user:' || p_user::text, 0));
  select * into s from public.challenge_settings where id = 1;

  -- 1. daily check-ins
  select * into r from public.point_rules where kind = 'daily_checkin' limit 1;
  if found and r.is_active then
    for c in
      select coalesce(ch.challenge_date, tx.d) as d, coalesce(ch.response in ('completed', 'standing'), false) as met
        from (select challenge_date, response from public.daily_checkins where user_id = p_user) ch
        full join (select distinct substr(ref, 9)::date as d from public.point_transactions
                    where user_id = p_user and source = 'checkin' and ref like 'checkin:%') tx
          on tx.d = ch.challenge_date
    loop
      perform public._award(p_user, 'checkin', 'checkin:' || c.d::text,
        c.met and c.d between s.start_date and s.end_date, r.amount,
        'Daily check-in — DAY ' || lpad((c.d - s.start_date + 1)::text, 2, '0'));
    end loop;
  end if;

  -- 2. streak bonuses
  select max_streak into v_max_streak from public.user_streaks(p_user, public.current_challenge_date());
  for r in select * from public.point_rules where kind = 'streak' and is_active order by threshold loop
    perform public._award(p_user, 'streak', 'streak:' || r.key, v_max_streak >= r.threshold, r.amount,
      r.label || ' (' || r.threshold || ' consecutive days)');
  end loop;

  -- 3. full challenge bonus
  select * into r from public.point_rules where kind = 'full_challenge' limit 1;
  if found and r.is_active then
    select count(*) into v_success from public.daily_checkins
     where user_id = p_user and response in ('completed', 'standing')
       and challenge_date between s.start_date and s.end_date;
    perform public._award(p_user, 'full_challenge', 'full_challenge', v_success >= (s.end_date - s.start_date + 1),
      r.amount, r.label);
  end if;

  -- 4. daily challenge completions
  select * into r from public.point_rules where kind = 'daily_challenge' limit 1;
  if found and r.is_active then
    for c in
      select cc.challenge_id, dc.title from public.challenge_completions cc
        join public.daily_challenges dc on dc.id = cc.challenge_id
       where cc.user_id = p_user
    loop
      perform public._award(p_user, 'daily_challenge', 'challenge:' || c.challenge_id::text, true, r.amount,
        'Daily challenge: ' || left(c.title, 60));
    end loop;
  end if;

  -- 5. achievements (loop: unlocking one may unlock others, e.g. COLLECTOR)
  loop
    v_new := 0;
    v_guard := v_guard + 1;
    for a in
      select * from public.achievements x
       where x.is_active and x.condition_type <> 'manual'
         and not exists (select 1 from public.user_achievements ua where ua.user_id = p_user and ua.achievement_id = x.id)
       order by x.sort_order
    loop
      if public._achievement_met(p_user, a) then
        insert into public.user_achievements (user_id, achievement_id) values (p_user, a.id)
        on conflict (user_id, achievement_id) do nothing;
        if a.points_reward > 0 then
          perform public._award(p_user, 'achievement', 'achievement:' || a.id::text, true, a.points_reward,
            'Achievement unlocked: ' || a.name);
        end if;
        v_new := v_new + 1;
      end if;
    end loop;
    exit when v_new = 0 or v_guard > 20;
  end loop;
end $$;

-- What happened in the current transaction (for RPC responses).
create or replace function public._tx_summary(p_user uuid)
returns jsonb language sql stable security definer set search_path = public, pg_temp as $$
  select jsonb_build_object(
    'points_delta', coalesce((select sum(amount) from public.point_transactions where user_id = p_user and created_at = now()), 0),
    'new_achievements', coalesce((
      select jsonb_agg(jsonb_build_object('id', a.id, 'name', a.name, 'description', a.description,
                                          'icon', a.icon, 'points_reward', a.points_reward) order by a.sort_order)
        from public.user_achievements ua join public.achievements a on a.id = ua.achievement_id
       where ua.user_id = p_user and ua.unlocked_at = now()), '[]'::jsonb)
  );
$$;

-- -----------------------------------------------------------------------------
-- Player RPCs
-- -----------------------------------------------------------------------------

create or replace function public.submit_checkin(p_response text)
returns jsonb language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_user uuid := auth.uid();
  s public.challenge_settings;
  v_today date := public.current_challenge_date();
  v_drop public.daily_drops;
begin
  if not public.is_member() then raise exception 'NNN_NOT_MEMBER'; end if;
  if p_response not in ('completed', 'standing', 'skip') then raise exception 'NNN_INVALID_RESPONSE'; end if;
  perform public.check_rate_limit(v_user, 'checkin', 10, interval '10 minutes');

  select * into s from public.challenge_settings where id = 1;
  if not s.is_active then raise exception 'NNN_NOT_ACTIVE'; end if;
  if v_today < s.start_date or v_today > s.end_date then raise exception 'NNN_OUTSIDE_WINDOW'; end if;

  -- The daily drop must be opened before reporting in (except by its author).
  select * into v_drop from public.daily_drops
   where publication_date = v_today and is_published;
  if found and v_drop.created_by is distinct from v_user
     and not exists (select 1 from public.drop_views where user_id = v_user and drop_id = v_drop.id) then
    raise exception 'NNN_VIEW_DROP_FIRST';
  end if;

  if exists (select 1 from public.daily_checkins where user_id = v_user and challenge_date = v_today) then
    raise exception 'NNN_ALREADY_CHECKED_IN';
  end if;

  insert into public.daily_checkins (user_id, challenge_date, response) values (v_user, v_today, p_response);
  perform public._reconcile_user(v_user);
  return public._tx_summary(v_user);
end $$;

-- Changing a submitted response is only possible for today, requires a reason
-- and is written to checkin_audit by trigger.
create or replace function public.change_checkin(p_response text, p_reason text)
returns jsonb language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_user uuid := auth.uid();
  v_today date := public.current_challenge_date();
  v_row public.daily_checkins;
begin
  if not public.is_member() then raise exception 'NNN_NOT_MEMBER'; end if;
  if p_response not in ('completed', 'standing', 'skip') then raise exception 'NNN_INVALID_RESPONSE'; end if;
  if char_length(trim(coalesce(p_reason, ''))) < 3 or char_length(p_reason) > 200 then
    raise exception 'NNN_REASON_REQUIRED';
  end if;
  perform public.check_rate_limit(v_user, 'checkin', 10, interval '10 minutes');

  select * into v_row from public.daily_checkins where user_id = v_user and challenge_date = v_today for update;
  if not found then raise exception 'NNN_NO_CHECKIN'; end if;
  if v_row.response = p_response then raise exception 'NNN_SAME_RESPONSE'; end if;
  if v_row.revision >= 3 then raise exception 'NNN_TOO_MANY_CHANGES'; end if;

  perform set_config('nnn.change_reason', trim(p_reason), true);
  update public.daily_checkins
     set response = p_response, revision = revision + 1, updated_at = now()
   where id = v_row.id;
  perform public._reconcile_user(v_user);
  return public._tx_summary(v_user);
end $$;

create or replace function public.mark_drop_viewed(p_drop_id uuid)
returns jsonb language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_user uuid := auth.uid();
begin
  if not public.is_member() then raise exception 'NNN_NOT_MEMBER'; end if;
  -- only live drops count as viewed (admin previews of scheduled drops do not)
  if exists (
    select 1 from public.daily_drops d
     where d.id = p_drop_id and d.is_published and d.publication_date <= public.current_challenge_date()
  ) then
    insert into public.drop_views (user_id, drop_id) values (v_user, p_drop_id)
    on conflict do nothing;
  elsif not (public.is_admin() and exists (select 1 from public.daily_drops where id = p_drop_id)) then
    raise exception 'NNN_NOT_FOUND';
  end if;
  perform public._reconcile_user(v_user);
  return public._tx_summary(v_user);
end $$;

create or replace function public.complete_daily_challenge(p_challenge_id uuid, p_response text)
returns jsonb language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_user uuid := auth.uid();
  v_ch public.daily_challenges;
begin
  if not public.is_member() then raise exception 'NNN_NOT_MEMBER'; end if;
  if char_length(coalesce(p_response, '')) > 280 then raise exception 'NNN_TOO_LONG'; end if;
  perform public.check_rate_limit(v_user, 'challenge', 20, interval '10 minutes');

  select * into v_ch from public.daily_challenges where id = p_challenge_id and is_published;
  if not found or v_ch.challenge_date > public.current_challenge_date() then raise exception 'NNN_NOT_FOUND'; end if;
  if v_ch.challenge_date < public.current_challenge_date() then raise exception 'NNN_CHALLENGE_EXPIRED'; end if;

  insert into public.challenge_completions (challenge_id, user_id, response)
  values (p_challenge_id, v_user, trim(coalesce(p_response, '')))
  on conflict (challenge_id, user_id) do nothing;
  if not found then raise exception 'NNN_ALREADY_COMPLETED'; end if;

  perform public._reconcile_user(v_user);
  return public._tx_summary(v_user);
end $$;

-- Called when the app loads: reconciles rewards, creates time-based
-- notifications and records presence. Idempotent.
create or replace function public.sync_my_state()
returns jsonb language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_user uuid := auth.uid();
  s public.challenge_settings;
  v_today date := public.current_challenge_date();
  v_left integer;
  d record;
begin
  if not public.is_member() then raise exception 'NNN_NOT_MEMBER'; end if;
  select * into s from public.challenge_settings where id = 1;

  -- throttled: every write fans out as a realtime event to the other player
  update public.profiles set last_seen_at = now()
   where id = v_user and (last_seen_at is null or last_seen_at < now() - interval '2 minutes');
  perform public._reconcile_user(v_user);

  if s.is_active and v_today between s.start_date and s.end_date then
    if v_today = s.start_date then
      perform public._notify(v_user, 'countdown', 'OPERATION NOVEMBER HAS BEGUN.',
        'Day 01 is live. The Council is watching.', '/', 'start:' || s.start_date);
    end if;
    v_left := s.end_date - v_today;
    if v_left in (5, 3, 1) then
      perform public._notify(v_user, 'countdown', 'ONLY ' || v_left || ' DAY' || case when v_left = 1 then '' else 'S' end || ' REMAIN.',
        'Final stretch. Stay focused, operative.', '/', 'remain:' || s.end_date || ':' || v_left);
    end if;
  end if;

  -- scheduled drops / challenges that went live since they were created
  for d in select id, title from public.daily_drops
            where is_published and publication_date = v_today and created_by is distinct from v_user loop
    perform public._notify(v_user, 'drop', 'NEW DAILY DROP AVAILABLE.', d.title, '/drop', 'drop:' || d.id);
  end loop;
  for d in select id, title from public.daily_challenges
            where is_published and challenge_date = v_today and created_by is distinct from v_user loop
    perform public._notify(v_user, 'challenge', 'NEW DAILY CHALLENGE.', d.title, '/challenges', 'challenge:' || d.id);
  end loop;

  return public._tx_summary(v_user);
end $$;

-- -----------------------------------------------------------------------------
-- Registration (invite-only, max two operatives)
-- -----------------------------------------------------------------------------

-- Pre-flight check used by the register form for friendly error messages.
-- The real enforcement happens in handle_new_user().
create or replace function public.validate_invite(p_code text, p_username text)
returns text language plpgsql stable security definer set search_path = public, pg_temp as $$
begin
  if (select count(*) from public.profiles) >= 2 then return 'group_full'; end if;
  if not exists (select 1 from public.invites
                  where code_hash = public.hash_invite(p_code) and used_at is null and expires_at > now()) then
    return 'invalid_invite';
  end if;
  if coalesce(p_username, '') !~ '^[A-Za-z0-9_-]{3,20}$' then return 'invalid_username'; end if;
  if exists (select 1 from public.profiles where lower(username) = lower(p_username)) then return 'username_taken'; end if;
  return 'ok';
end $$;

create or replace function public.handle_new_user()
returns trigger language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_code text := new.raw_user_meta_data ->> 'invite_code';
  v_username text := trim(coalesce(new.raw_user_meta_data ->> 'username', ''));
  v_invite public.invites;
begin
  perform pg_advisory_xact_lock(hashtextextended('nnn_signup', 0));

  if (select count(*) from public.profiles) >= 2 then
    raise exception 'NNN_GROUP_FULL';
  end if;

  select * into v_invite from public.invites
   where code_hash = public.hash_invite(v_code) and used_at is null and expires_at > now()
   for update;
  if not found then
    raise exception 'NNN_INVITE_INVALID';
  end if;

  if v_username !~ '^[A-Za-z0-9_-]{3,20}$' then
    raise exception 'NNN_USERNAME_INVALID';
  end if;

  insert into public.profiles (id, username, role) values (new.id, v_username, v_invite.role);
  update public.invites set used_by = new.id, used_at = now() where code_hash = v_invite.code_hash;
  return new;
end $$;

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- Run ONCE from the Supabase SQL editor to get the administrator's invite code.
create or replace function public.create_bootstrap_invite()
returns text language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_code text := 'NNN-' || upper(encode(extensions.gen_random_bytes(6), 'hex'));
begin
  if exists (select 1 from public.profiles where role = 'admin') then
    raise exception 'An administrator already exists. Use the admin panel to invite the second operative.';
  end if;
  delete from public.invites where role = 'admin' and used_at is null;
  insert into public.invites (code_hash, role, expires_at) values (public.hash_invite(v_code), 'admin', now() + interval '30 days');
  return v_code;
end $$;

-- -----------------------------------------------------------------------------
-- Admin RPCs
-- -----------------------------------------------------------------------------

create or replace function public.admin_create_invite()
returns text language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_code text := 'NNN-' || upper(encode(extensions.gen_random_bytes(6), 'hex'));
begin
  if not public.is_admin() then raise exception 'NNN_FORBIDDEN'; end if;
  perform public.check_rate_limit(auth.uid(), 'invite', 5, interval '1 hour');
  if (select count(*) from public.profiles) >= 2 then raise exception 'NNN_GROUP_FULL'; end if;
  -- only one outstanding invite at a time
  delete from public.invites where used_at is null;
  insert into public.invites (code_hash, role, created_by) values (public.hash_invite(v_code), 'player', auth.uid());
  return v_code;
end $$;

create or replace function public.admin_award_bonus(p_user uuid, p_amount integer, p_reason text)
returns void language plpgsql security definer set search_path = public, pg_temp as $$
begin
  if not public.is_admin() then raise exception 'NNN_FORBIDDEN'; end if;
  if p_amount is null or p_amount = 0 or p_amount not between -500 and 500 then raise exception 'NNN_INVALID_AMOUNT'; end if;
  if char_length(trim(coalesce(p_reason, ''))) < 3 or char_length(p_reason) > 160 then raise exception 'NNN_REASON_REQUIRED'; end if;
  if not exists (select 1 from public.profiles where id = p_user) then raise exception 'NNN_NOT_FOUND'; end if;
  perform public.check_rate_limit(auth.uid(), 'bonus', 20, interval '1 hour');

  insert into public.point_transactions (user_id, amount, reason, source, awarded_by)
  values (p_user, p_amount, 'BONUS: ' || trim(p_reason), 'bonus', auth.uid());
  perform public._notify(p_user, 'bonus',
    case when p_amount > 0 then 'BONUS AUTHORIZED: +' || p_amount || ' POINTS.' else 'PENALTY ISSUED: ' || p_amount || ' POINTS.' end,
    trim(p_reason), '/profile', null);
  perform public._reconcile_user(p_user);
end $$;

create or replace function public.admin_grant_achievement(p_user uuid, p_achievement uuid)
returns void language plpgsql security definer set search_path = public, pg_temp as $$
declare
  a public.achievements;
begin
  if not public.is_admin() then raise exception 'NNN_FORBIDDEN'; end if;
  select * into a from public.achievements where id = p_achievement;
  if not found or not exists (select 1 from public.profiles where id = p_user) then raise exception 'NNN_NOT_FOUND'; end if;
  insert into public.user_achievements (user_id, achievement_id, awarded_by) values (p_user, a.id, auth.uid())
  on conflict (user_id, achievement_id) do nothing;
  if not found then raise exception 'NNN_ALREADY_UNLOCKED'; end if;
  if a.points_reward > 0 then
    perform public._award(p_user, 'achievement', 'achievement:' || a.id::text, true, a.points_reward,
      'Achievement unlocked: ' || a.name);
  end if;
  perform public._reconcile_user(p_user);
end $$;

create or replace function public.admin_recalculate_all()
returns void language plpgsql security definer set search_path = public, pg_temp as $$
declare
  p record;
begin
  if not public.is_admin() then raise exception 'NNN_FORBIDDEN'; end if;
  for p in select id from public.profiles loop
    perform public._reconcile_user(p.id);
  end loop;
end $$;

-- -----------------------------------------------------------------------------
-- Triggers
-- -----------------------------------------------------------------------------

create trigger challenge_settings_validate before insert or update on public.challenge_settings
  for each row execute function public.validate_settings();
create trigger daily_drops_touch before update on public.daily_drops
  for each row execute function public.touch_updated_at();
create trigger point_rules_touch before update on public.point_rules
  for each row execute function public.touch_updated_at();

-- Audit every check-in submission and change.
create or replace function public.audit_checkin()
returns trigger language plpgsql security definer set search_path = public, pg_temp as $$
begin
  if tg_op = 'INSERT' then
    insert into public.checkin_audit (checkin_id, user_id, challenge_date, old_response, new_response, reason, changed_by)
    values (new.id, new.user_id, new.challenge_date, null, new.response, 'initial submission', auth.uid());
  elsif new.response is distinct from old.response then
    insert into public.checkin_audit (checkin_id, user_id, challenge_date, old_response, new_response, reason, changed_by)
    values (new.id, new.user_id, new.challenge_date, old.response, new.response,
            nullif(current_setting('nnn.change_reason', true), ''), auth.uid());
  end if;
  return new;
end $$;
create trigger daily_checkins_audit after insert or update on public.daily_checkins
  for each row execute function public.audit_checkin();

-- Notifications when points move (friend earned, lead changes).
create or replace function public.on_points_change()
returns trigger language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_me text;
  o record;
  v_mine_after integer;
  v_mine_before integer;
  v_other integer;
begin
  select username into v_me from public.profiles where id = new.user_id;
  select coalesce(sum(amount), 0) into v_mine_after from public.point_transactions where user_id = new.user_id;
  v_mine_before := v_mine_after - new.amount;

  for o in select id, username from public.profiles where id <> new.user_id loop
    select coalesce(sum(amount), 0) into v_other from public.point_transactions where user_id = o.id;
    if new.amount > 0 then
      perform public._notify(o.id, 'points', 'YOUR FRIEND JUST EARNED ' || new.amount || ' POINTS.',
        v_me || ': ' || new.reason, '/leaderboard', null);
    end if;
    if v_mine_before <= v_other and v_mine_after > v_other then
      perform public._notify(o.id, 'lead', 'YOU HAVE LOST YOUR LEAD.',
        v_me || ' has taken position #1. Respond accordingly.', '/leaderboard', null);
      perform public._notify(new.user_id, 'lead', 'YOU HAVE TAKEN THE LEAD.',
        'Position #1 secured. ' || o.username || ' has been notified.', '/leaderboard', null);
    elsif v_mine_before > v_other and v_mine_after <= v_other then
      perform public._notify(new.user_id, 'lead', 'YOU HAVE LOST YOUR LEAD.',
        o.username || ' now holds position #1.', '/leaderboard', null);
    end if;
  end loop;
  return new;
end $$;
create trigger point_transactions_notify after insert on public.point_transactions
  for each row execute function public.on_points_change();

create or replace function public.on_achievement_unlocked()
returns trigger language plpgsql security definer set search_path = public, pg_temp as $$
declare
  a public.achievements;
  v_me text;
begin
  select * into a from public.achievements where id = new.achievement_id;
  select username into v_me from public.profiles where id = new.user_id;
  perform public._notify(new.user_id, 'achievement', 'YOU UNLOCKED AN ACHIEVEMENT.',
    a.name || ' — ' || a.description, '/achievements', 'achievement:' || a.id);
  perform public._notify(p.id, 'achievement', upper(v_me) || ' UNLOCKED ' || a.name || '.',
    a.description, '/achievements', 'friend_achievement:' || new.user_id || ':' || a.id)
    from public.profiles p where p.id <> new.user_id;
  return new;
end $$;
create trigger user_achievements_notify after insert on public.user_achievements
  for each row execute function public.on_achievement_unlocked();

create or replace function public.on_content_published()
returns trigger language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_date date;
begin
  if not new.is_published then return new; end if;
  if tg_table_name = 'daily_drops' then
    v_date := new.publication_date;
  else
    v_date := new.challenge_date;
  end if;
  if v_date <> public.current_challenge_date() then return new; end if;

  if tg_table_name = 'daily_drops' then
    perform public._notify(p.id, 'drop', 'NEW DAILY DROP AVAILABLE.', new.title, '/drop', 'drop:' || new.id)
       from public.profiles p where p.id is distinct from new.created_by;
  else
    perform public._notify(p.id, 'challenge', 'NEW DAILY CHALLENGE.', new.title, '/challenges', 'challenge:' || new.id)
       from public.profiles p where p.id is distinct from new.created_by;
  end if;
  return new;
end $$;
create trigger daily_drops_published after insert or update on public.daily_drops
  for each row execute function public.on_content_published();
create trigger daily_challenges_published after insert or update on public.daily_challenges
  for each row execute function public.on_content_published();

-- Changing the challenge window re-evaluates both players.
create or replace function public.on_settings_changed()
returns trigger language plpgsql security definer set search_path = public, pg_temp as $$
declare
  p record;
begin
  for p in select id from public.profiles loop
    perform public._reconcile_user(p.id);
  end loop;
  return new;
end $$;
create trigger challenge_settings_reconcile after update on public.challenge_settings
  for each row execute function public.on_settings_changed();

-- Username changes are rate limited.
create or replace function public.on_profile_update()
returns trigger language plpgsql security definer set search_path = public, pg_temp as $$
begin
  if new.username is distinct from old.username and auth.uid() is not null then
    perform public.check_rate_limit(auth.uid(), 'rename', 5, interval '1 day');
  end if;
  return new;
end $$;
create trigger profiles_update_guard before update on public.profiles
  for each row execute function public.on_profile_update();

-- -----------------------------------------------------------------------------
-- Privileges
-- -----------------------------------------------------------------------------

revoke all on all tables in schema public from anon, authenticated;
revoke all on all sequences in schema public from anon, authenticated;
revoke execute on all functions in schema public from public, anon, authenticated;

grant usage on schema public to anon, authenticated;

-- read access (rows are further filtered by RLS)
grant select on public.profiles, public.challenge_settings, public.point_rules, public.daily_drops,
  public.drop_views, public.daily_checkins, public.checkin_audit, public.point_transactions,
  public.achievements, public.user_achievements, public.daily_challenges, public.challenge_completions,
  public.notifications, public.invites to authenticated;

-- self-service profile edits: only these columns, never role
grant update (username, avatar_url, player_title, last_seen_at) on public.profiles to authenticated;
-- notifications: mark as read / clear
grant update (is_read) on public.notifications to authenticated;
grant delete on public.notifications to authenticated;
-- admin content management (RLS restricts to the admin)
grant insert, update, delete on public.daily_drops, public.daily_challenges, public.achievements to authenticated;
grant update (name, start_date, end_date, timezone, is_active, night_owl_start_hour, night_owl_end_hour, early_bird_hour)
  on public.challenge_settings to authenticated;
grant update (label, amount, threshold, is_active) on public.point_rules to authenticated;

-- functions callable from the app
grant execute on function public.is_member(), public.is_admin(), public.current_challenge_date() to authenticated;
grant execute on function public.get_player_stats(), public.submit_checkin(text), public.change_checkin(text, text),
  public.mark_drop_viewed(uuid), public.complete_daily_challenge(uuid, text), public.sync_my_state(),
  public.admin_create_invite(), public.admin_award_bonus(uuid, integer, text),
  public.admin_grant_achievement(uuid, uuid), public.admin_recalculate_all() to authenticated;
grant execute on function public.validate_invite(text, text) to anon, authenticated;

-- -----------------------------------------------------------------------------
-- Row Level Security
-- -----------------------------------------------------------------------------

alter table public.profiles              enable row level security;
alter table public.invites               enable row level security;
alter table public.challenge_settings    enable row level security;
alter table public.point_rules           enable row level security;
alter table public.daily_drops           enable row level security;
alter table public.drop_views            enable row level security;
alter table public.daily_checkins        enable row level security;
alter table public.checkin_audit         enable row level security;
alter table public.point_transactions    enable row level security;
alter table public.achievements          enable row level security;
alter table public.user_achievements     enable row level security;
alter table public.daily_challenges      enable row level security;
alter table public.challenge_completions enable row level security;
alter table public.notifications         enable row level security;
alter table public.rate_limit_events     enable row level security;

-- profiles
create policy "members read profiles" on public.profiles for select to authenticated using (public.is_member());
create policy "update own profile" on public.profiles for update to authenticated
  using (id = auth.uid()) with check (id = auth.uid());

-- invites (admin only; codes are stored hashed)
create policy "admin reads invites" on public.invites for select to authenticated using (public.is_admin());

-- settings / rules
create policy "members read settings" on public.challenge_settings for select to authenticated using (public.is_member());
create policy "admin updates settings" on public.challenge_settings for update to authenticated
  using (public.is_admin()) with check (public.is_admin());
create policy "members read rules" on public.point_rules for select to authenticated using (public.is_member());
create policy "admin updates rules" on public.point_rules for update to authenticated
  using (public.is_admin()) with check (public.is_admin());

-- daily drops: admin sees everything, the other player only published + live
create policy "read live drops" on public.daily_drops for select to authenticated using (
  public.is_admin() or (public.is_member() and is_published and publication_date <= public.current_challenge_date())
);
create policy "admin inserts drops" on public.daily_drops for insert to authenticated with check (public.is_admin());
create policy "admin updates drops" on public.daily_drops for update to authenticated
  using (public.is_admin()) with check (public.is_admin());
create policy "admin deletes drops" on public.daily_drops for delete to authenticated using (public.is_admin());

create policy "members read drop views" on public.drop_views for select to authenticated using (public.is_member());

-- check-ins and ledgers: readable by the group, writable only through RPCs
create policy "members read checkins" on public.daily_checkins for select to authenticated using (public.is_member());
create policy "members read checkin audit" on public.checkin_audit for select to authenticated using (public.is_member());
create policy "members read transactions" on public.point_transactions for select to authenticated using (public.is_member());
create policy "members read user achievements" on public.user_achievements for select to authenticated using (public.is_member());

-- achievements catalog
create policy "members read achievements" on public.achievements for select to authenticated using (public.is_member());
create policy "admin inserts achievements" on public.achievements for insert to authenticated with check (public.is_admin());
create policy "admin updates achievements" on public.achievements for update to authenticated
  using (public.is_admin()) with check (public.is_admin());
create policy "admin deletes achievements" on public.achievements for delete to authenticated using (public.is_admin());

-- daily challenges
create policy "read live challenges" on public.daily_challenges for select to authenticated using (
  public.is_admin() or (public.is_member() and is_published and challenge_date <= public.current_challenge_date())
);
create policy "admin inserts challenges" on public.daily_challenges for insert to authenticated with check (public.is_admin());
create policy "admin updates challenges" on public.daily_challenges for update to authenticated
  using (public.is_admin()) with check (public.is_admin());
create policy "admin deletes challenges" on public.daily_challenges for delete to authenticated using (public.is_admin());
create policy "members read completions" on public.challenge_completions for select to authenticated using (public.is_member());

-- notifications are private
create policy "read own notifications" on public.notifications for select to authenticated using (user_id = auth.uid());
create policy "update own notifications" on public.notifications for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
create policy "delete own notifications" on public.notifications for delete to authenticated using (user_id = auth.uid());

-- rate_limit_events: no policies => no client access

-- -----------------------------------------------------------------------------
-- Realtime
-- -----------------------------------------------------------------------------

do $$
begin
  if not exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
    create publication supabase_realtime;
  end if;
end $$;

alter publication supabase_realtime add table
  public.profiles, public.point_transactions, public.daily_checkins, public.user_achievements,
  public.notifications, public.daily_drops, public.daily_challenges, public.challenge_completions,
  public.challenge_settings;

-- -----------------------------------------------------------------------------
-- Seed data
-- -----------------------------------------------------------------------------

insert into public.challenge_settings (id, start_date, end_date, timezone)
values (
  1,
  make_date(extract(year from now() at time zone 'Europe/Ljubljana')::integer, 11, 1),
  make_date(extract(year from now() at time zone 'Europe/Ljubljana')::integer, 11, 30),
  'Europe/Ljubljana'
);

insert into public.point_rules (key, kind, label, amount, threshold) values
  ('daily_checkin',   'daily_checkin',   'Daily check-in completed',      10,  null),
  ('streak_7',        'streak',          'One-week streak bonus',         30,  7),
  ('streak_14',       'streak',          'Two-week streak bonus',         60,  14),
  ('full_challenge',  'full_challenge',  'Completed the entire challenge', 150, null),
  ('daily_challenge', 'daily_challenge', 'Daily challenge completed',      5,   null);

insert into public.achievements (code, name, description, icon, points_reward, condition_type, condition_value, sort_order) values
  ('first_blood',   'FIRST BLOOD',       'Complete your first daily check-in.',                 'crosshair',    5,   'first_checkin',      1,   10),
  ('three_day',     'THREE-DAY STREAK',  'Complete three consecutive daily check-ins.',         'flame',        10,  'streak',             3,   20),
  ('week_warrior',  'ONE WEEK WARRIOR',  'Complete seven consecutive check-ins.',               'shield',       20,  'streak',             7,   30),
  ('two_week',      'TWO WEEK LEGEND',   'Complete fourteen consecutive check-ins.',            'swords',       40,  'streak',             14,  40),
  ('unbreakable',   'UNBREAKABLE',       'Complete all thirty daily check-ins.',                'gem',          100, 'total_checkins',     30,  50),
  ('night_owl',     'NIGHT OWL',         'Submit a check-in during the late-night window.',     'moon',         10,  'night_owl',          1,   60),
  ('early_bird',    'EARLY BIRD',        'Submit a check-in before 8 AM.',                      'sunrise',      10,  'early_bird',         1,   70),
  ('grinder',       'THE GRINDER',       'Earn 100 total points.',                              'zap',          15,  'total_points',       100, 80),
  ('collector',     'COLLECTOR',         'Unlock five achievements.',                           'medal',        25,  'achievement_count',  5,   90),
  ('final_boss',    'FINAL BOSS',        'Complete the entire challenge without missing a day.', 'crown',       200, 'challenge_complete', 1,   100),
  ('spectator',     'THE SPECTATOR',     'Open ten daily drops.',                               'eye',          10,  'drops_viewed',       10,  110),
  ('side_quester',  'SIDE QUESTER',      'Complete five daily challenges.',                     'target',       15,  'daily_challenges',   5,   120);

-- -----------------------------------------------------------------------------
-- Storage: private bucket for drops, challenge images and avatars
-- -----------------------------------------------------------------------------

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('nnn-media', 'nnn-media', false, 5242880, array['image/png', 'image/jpeg', 'image/webp', 'image/gif'])
on conflict (id) do update
  set public = false, file_size_limit = excluded.file_size_limit, allowed_mime_types = excluded.allowed_mime_types;

-- Unpublished / scheduled drop images stay hidden from the other player.
create or replace function public.can_read_media(p_name text)
returns boolean language sql stable security definer set search_path = public, pg_temp as $$
  select public.is_member() and (
    public.is_admin()
    or p_name like 'avatars/%'
    or exists (select 1 from public.daily_drops d where d.image_url = p_name and d.is_published
                 and d.publication_date <= public.current_challenge_date())
    or exists (select 1 from public.daily_challenges c where c.image_url = p_name and c.is_published
                 and c.challenge_date <= public.current_challenge_date())
  );
$$;

create or replace function public.can_write_media(p_name text)
returns boolean language sql stable security definer set search_path = public, pg_temp as $$
  select public.is_member() and (
    (public.is_admin() and (p_name like 'drops/%' or p_name like 'challenges/%'))
    or p_name like 'avatars/' || auth.uid()::text || '/%'
  );
$$;
grant execute on function public.can_read_media(text), public.can_write_media(text) to authenticated;

create policy "nnn media read" on storage.objects for select to authenticated
  using (bucket_id = 'nnn-media' and public.can_read_media(name));
create policy "nnn media insert" on storage.objects for insert to authenticated
  with check (bucket_id = 'nnn-media' and public.can_write_media(name));
create policy "nnn media update" on storage.objects for update to authenticated
  using (bucket_id = 'nnn-media' and public.can_write_media(name))
  with check (bucket_id = 'nnn-media' and public.can_write_media(name));
create policy "nnn media delete" on storage.objects for delete to authenticated
  using (bucket_id = 'nnn-media' and public.can_write_media(name));
