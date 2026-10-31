alter table auth.users add column if not exists encrypted_password text;
create or replace function public._e2e_notify() returns trigger language plpgsql as $$
begin
  perform pg_notify('nnn_changes', json_build_object(
    'table', tg_table_name, 'type', tg_op,
    'record', case when tg_op = 'DELETE' then null else to_jsonb(new) end,
    'old_record', case when tg_op = 'INSERT' then null else to_jsonb(old) end)::text);
  return null;
end $$;
do $$ declare t text; begin
  foreach t in array array['profiles','point_transactions','daily_checkins','user_achievements','notifications','daily_drops','daily_challenges','challenge_completions','challenge_settings'] loop
    execute format('create trigger _e2e_rt after insert or update or delete on public.%I for each row execute function public._e2e_notify()', t);
  end loop;
end $$;
