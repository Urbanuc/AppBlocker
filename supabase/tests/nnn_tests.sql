-- NNN CONTROL database test-suite (plain PostgreSQL + supabase_stubs.sql).
-- Every assertion raises on failure; ON_ERROR_STOP aborts the run.

create schema t;
grant usage on schema t to anon, authenticated;

create function t.expect_error(p_sql text, p_pattern text) returns void language plpgsql as $$
begin
  begin
    execute p_sql;
  exception when others then
    if sqlerrm !~* p_pattern then
      raise exception 'expected error matching "%" but got "%" for: %', p_pattern, sqlerrm, p_sql;
    end if;
    return;
  end;
  raise exception 'expected error matching "%" but statement succeeded: %', p_pattern, p_sql;
end $$;
create function t.ok(p_cond boolean, p_msg text) returns void language plpgsql as $$
begin
  if p_cond is distinct from true then raise exception 'ASSERTION FAILED: %', p_msg; end if;
end $$;
grant execute on all functions in schema t to anon, authenticated;

-- shared ids
\set admin '\'00000000-0000-0000-0000-00000000000a\''
\set player '\'00000000-0000-0000-0000-00000000000b\''
\set intruder '\'00000000-0000-0000-0000-00000000000c\''

-- move the challenge window so that "today" is day 7
update public.challenge_settings set start_date = current_challenge_date() - 6, end_date = current_challenge_date() + 23,
  early_bird_hour = 1;
-- time-of-day achievements would make results depend on when the suite runs
update public.achievements set is_active = false where code in ('night_owl', 'early_bird');

-- ---------------------------------------------------------------- registration
select t.expect_error($$insert into auth.users (id, raw_user_meta_data) values ('00000000-0000-0000-0000-0000000000ff', '{"invite_code":"NNN-NOPE","username":"ghost"}')$$, 'NNN_INVITE_INVALID');

select public.create_bootstrap_invite() as admin_code \gset
select t.ok(public.validate_invite(:'admin_code', 'commander') = 'ok', 'bootstrap invite validates');
select t.ok(public.validate_invite(:'admin_code', 'x') = 'invalid_username', 'username validated');
insert into auth.users (id, raw_user_meta_data)
values (:admin, jsonb_build_object('invite_code', lower(:'admin_code'), 'username', 'Commander'));
select t.ok((select role from public.profiles where id = :admin) = 'admin', 'first operative is admin');
select t.ok(public.validate_invite(:'admin_code', 'again') = 'invalid_invite', 'invite is single-use');
select t.expect_error('select public.create_bootstrap_invite()', 'already exists');

-- admin invites the second operative
set role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000a', false);
select public.admin_create_invite() as player_code \gset
reset role;
select t.ok(public.validate_invite(:'player_code', 'commander') = 'username_taken', 'case-insensitive username uniqueness');
insert into auth.users (id, raw_user_meta_data)
values (:player, jsonb_build_object('invite_code', :'player_code', 'username', 'Sergeant'));
select t.ok((select role from public.profiles where id = :player) = 'player', 'second operative is player');

-- group is now full
select t.ok(public.validate_invite('whatever', 'third') = 'group_full', 'group full reported');
select t.expect_error($$insert into auth.users (id, raw_user_meta_data) values ('00000000-0000-0000-0000-00000000000c', '{"invite_code":"x","username":"third"}')$$, 'NNN_GROUP_FULL');

-- ---------------------------------------------------------------- outsiders
set role anon;
select t.expect_error('select * from public.profiles', 'permission denied');
select t.expect_error('select public.submit_checkin(''completed'')', 'permission denied');
reset role;

-- an authenticated user without a profile sees nothing and can do nothing
set role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000c', false);
select t.ok((select count(*) from public.profiles) = 0, 'non-member sees no profiles');
select t.expect_error('select public.submit_checkin(''completed'')', 'NNN_NOT_MEMBER');
select t.expect_error('select * from public.get_player_stats()', 'NNN_NOT_MEMBER');
reset role;

-- ---------------------------------------------------------------- player permissions
set role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000b', false);
select t.ok((select count(*) from public.profiles) = 2, 'member sees both profiles');
select t.expect_error($$insert into public.point_transactions (user_id, amount, reason, source) values ('00000000-0000-0000-0000-00000000000b', 1000, 'hax', 'bonus')$$, 'permission denied');
select t.expect_error($$update public.profiles set role = 'admin' where id = '00000000-0000-0000-0000-00000000000b'$$, 'permission denied');
select t.expect_error($$insert into public.daily_checkins (user_id, challenge_date, response) values ('00000000-0000-0000-0000-00000000000b', current_date, 'completed')$$, 'permission denied');
select t.expect_error($$insert into public.daily_drops (title, publication_date) values ('x', current_date)$$, 'row-level security');
select t.expect_error($$select public.admin_award_bonus('00000000-0000-0000-0000-00000000000b', 500, 'self-dealing')$$, 'NNN_FORBIDDEN');
select t.expect_error($$select public.admin_create_invite()$$, 'NNN_FORBIDDEN');
-- updating the settings row silently affects 0 rows for non-admins (RLS)
update public.challenge_settings set name = 'HACKED';
select t.ok((select name from public.challenge_settings) <> 'HACKED', 'player cannot change settings');
update public.profiles set username = 'Commander2' where id = '00000000-0000-0000-0000-00000000000a';
select t.ok((select username from public.profiles where id = '00000000-0000-0000-0000-00000000000a') = 'Commander', 'cannot edit the other profile');
update public.profiles set username = 'Sarge', player_title = 'THE MONK' where id = '00000000-0000-0000-0000-00000000000b';
select t.ok((select username from public.profiles where id = '00000000-0000-0000-0000-00000000000b') = 'Sarge', 'can edit own profile');
select t.expect_error($$update public.profiles set avatar_url = 'avatars/00000000-0000-0000-0000-00000000000a/x.png' where id = '00000000-0000-0000-0000-00000000000b'$$, 'profiles_avatar_path');
reset role;

-- ---------------------------------------------------------------- daily drop gate + check-in
set role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000a', false);
insert into public.daily_drops (title, caption, publication_date, is_published)
values ('Today''s briefing', 'Stay strong', current_challenge_date(), true);
insert into public.daily_drops (title, caption, publication_date, is_published)
values ('Tomorrow''s secret', 'Classified', current_challenge_date() + 1, true);
select t.ok((select count(*) from public.daily_drops) = 2, 'admin sees scheduled drops');
reset role;
select t.ok((select count(*) from public.notifications where user_id = :player and kind = 'drop') = 1, 'drop notification sent to player only once');
select t.ok((select count(*) from public.notifications where user_id = :admin and kind = 'drop') = 0, 'author not notified of own drop');

set role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000b', false);
select t.ok((select count(*) from public.daily_drops) = 1, 'player cannot see scheduled drop');
select t.expect_error($$select public.submit_checkin('completed')$$, 'NNN_VIEW_DROP_FIRST');
select public.mark_drop_viewed((select id from public.daily_drops));
select (public.submit_checkin('completed')) as r \gset
select t.ok((:'r'::jsonb ->> 'points_delta')::int = 15, 'check-in +10 and FIRST BLOOD +5, got ' || :'r');
select t.ok(jsonb_array_length(:'r'::jsonb -> 'new_achievements') = 1, 'one achievement unlocked');
select t.expect_error($$select public.submit_checkin('standing')$$, 'NNN_ALREADY_CHECKED_IN');
select t.expect_error($$select public.change_checkin('skip', '')$$, 'NNN_REASON_REQUIRED');
select (public.change_checkin('skip', 'honest mistake')) as r2 \gset
select t.ok((:'r2'::jsonb ->> 'points_delta')::int = -10, 'changing to skip reverses check-in points, got ' || :'r2');
select t.ok((select count(*) from public.checkin_audit where user_id = '00000000-0000-0000-0000-00000000000b') = 2, 'audit trail recorded');
select t.ok((select reason from public.checkin_audit where user_id = '00000000-0000-0000-0000-00000000000b' order by id desc limit 1) = 'honest mistake', 'audit reason stored');
select public.change_checkin('standing', 'actually still standing');
select t.expect_error($$select public.change_checkin('completed', 'third change')$$, 'NNN_TOO_MANY_CHANGES');
select t.ok((select sum(amount) from public.point_transactions where user_id = '00000000-0000-0000-0000-00000000000b') = 15, 'net points 15 after flip-flop');
-- sync is idempotent
select public.sync_my_state();
select public.sync_my_state();
select t.ok((select sum(amount) from public.point_transactions where user_id = '00000000-0000-0000-0000-00000000000b') = 15, 'sync is idempotent');
select t.ok((select count(*) from public.notifications) = (select count(*) from public.notifications where user_id = '00000000-0000-0000-0000-00000000000b'), 'only own notifications visible');
update public.notifications set is_read = true;
select t.ok((select bool_and(is_read) from public.notifications), 'mark notifications read');
select t.expect_error($$update public.notifications set title = 'x'$$, 'permission denied');
reset role;

-- ---------------------------------------------------------------- streaks & bonuses
-- seed six previous successful days for the admin (as if submitted then)
insert into public.daily_checkins (user_id, challenge_date, response, created_at)
select :admin, current_challenge_date() - g, 'completed',
       ((current_challenge_date() - g) + time '00:30') at time zone 'Europe/Ljubljana'
  from generate_series(1, 6) g;
-- pin the player's check-in to midday so EARLY BIRD stays deterministic
update public.daily_checkins set created_at = (challenge_date + time '12:00') at time zone 'Europe/Ljubljana' where user_id = :player;
update public.achievements set is_active = true where code = 'early_bird';
set role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000a', false);
select (public.submit_checkin('completed')) as r3 \gset
-- 7 check-ins x10 + streak_7 30 + first blood 5 + three-day 10 + week warrior 20 + early bird 10 = 145
-- 145 >= 100 -> THE GRINDER +15 = 160; achievements = 5 -> COLLECTOR +25 = 185
select t.ok((select sum(amount) from public.point_transactions where user_id = '00000000-0000-0000-0000-00000000000a') = 185,
  'admin total 185, got ' || (select sum(amount) from public.point_transactions where user_id = '00000000-0000-0000-0000-00000000000a'));
select t.ok((select current_streak from public.get_player_stats() where username = 'Commander') = 7, 'current streak 7');
select t.ok((select achievements_count from public.get_player_stats() where username = 'Commander') = 6, '6 achievements');
select t.ok((select count(*) from public.user_achievements ua join public.achievements a on a.id = ua.achievement_id
             where ua.user_id = '00000000-0000-0000-0000-00000000000a' and a.code = 'collector') = 1, 'COLLECTOR cascades');

-- admin bonus, daily challenge
select public.admin_award_bonus('00000000-0000-0000-0000-00000000000b', 50, 'Best meme of the week');
select t.expect_error($$select public.admin_award_bonus('00000000-0000-0000-0000-00000000000b', 50, '')$$, 'NNN_REASON_REQUIRED');
insert into public.daily_challenges (title, description, challenge_date) values ('Post your most ridiculous meme', 'Go.', current_challenge_date());
insert into public.daily_challenges (title, description, challenge_date) values ('Future', 'Later.', current_challenge_date() + 2);
select public.admin_recalculate_all();
reset role;
select t.ok((select count(*) from public.notifications where user_id = :player and kind = 'bonus') = 1, 'bonus notification');
select t.ok((select count(*) from public.notifications where user_id = :player and kind = 'lead') >= 1, 'lead change notification');

set role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000b', false);
select t.ok((select count(*) from public.daily_challenges) = 1, 'player sees only live challenges');
select (public.complete_daily_challenge((select id from public.daily_challenges), 'my meme')) as r4 \gset
select t.ok((:'r4'::jsonb ->> 'points_delta')::int = 5, 'daily challenge +5');
select t.expect_error($$select public.complete_daily_challenge((select id from public.daily_challenges), 'again')$$, 'NNN_ALREADY_COMPLETED');
select t.ok((select total_points from public.get_player_stats() where username = 'Sarge') = 70, 'player total 70');
reset role;

-- ---------------------------------------------------------------- storage policies
insert into storage.objects (bucket_id, name) values ('nnn-media', 'drops/future.png');
update public.daily_drops set image_url = 'drops/future.png' where publication_date > current_challenge_date();
set role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000b', false);
select t.expect_error($$insert into storage.objects (bucket_id, name) values ('nnn-media', 'drops/evil.png')$$, 'row-level security');
insert into storage.objects (bucket_id, name) values ('nnn-media', 'avatars/00000000-0000-0000-0000-00000000000b/me.png');
select t.expect_error($$insert into storage.objects (bucket_id, name) values ('nnn-media', 'avatars/00000000-0000-0000-0000-00000000000a/me.png')$$, 'row-level security');
select t.ok((select count(*) from storage.objects where name = 'drops/future.png') = 0, 'scheduled drop image hidden from player');
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000a', false);
select t.ok((select count(*) from storage.objects where name = 'drops/future.png') = 1, 'admin sees scheduled drop image');
insert into storage.objects (bucket_id, name) values ('nnn-media', 'drops/new.png');
reset role;

-- ---------------------------------------------------------------- window rules
update public.challenge_settings set start_date = current_challenge_date() + 1, end_date = current_challenge_date() + 30;
set role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000b', false);
delete from public.notifications;
select t.ok((select count(*) from public.notifications) = 0, 'can clear own notifications');
reset role;
delete from public.daily_checkins where user_id = :player;
set role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000b', false);
select t.expect_error($$select public.submit_checkin('completed')$$, 'NNN_OUTSIDE_WINDOW');
reset role;
select t.expect_error($$update public.challenge_settings set timezone = 'Mars/Olympus'$$, 'time zone');

select 'ok' as nnn_tests;
