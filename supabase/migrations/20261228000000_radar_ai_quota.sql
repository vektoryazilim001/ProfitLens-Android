create table if not exists public.radar_ai_usage (
  user_id uuid not null references auth.users(id) on delete cascade,
  day date not null default current_date,
  used int not null default 0,
  primary key (user_id, day)
);
alter table public.radar_ai_usage enable row level security;
revoke all on public.radar_ai_usage from anon, authenticated;

create or replace function public.consume_radar_ai_quota()
returns boolean language plpgsql security definer set search_path = '' as $$
declare allowed int;
begin
  if auth.uid() is null then return false; end if;
  insert into public.radar_ai_usage as u (user_id, used) values (auth.uid(), 1)
  on conflict (user_id, day) do update set used = u.used + 1 where u.used < 10
  returning u.used into allowed;
  return allowed is not null;
end $$;
revoke all on function public.consume_radar_ai_quota() from public, anon;
grant execute on function public.consume_radar_ai_quota() to authenticated;
