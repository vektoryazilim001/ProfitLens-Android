create table if not exists public.calculation_records (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  record_id text not null,
  payload jsonb not null,
  updated_at timestamptz not null default now(),
  constraint calculation_records_user_record_unique unique (user_id, record_id)
);
create index if not exists calculation_records_user_updated_idx
  on public.calculation_records(user_id, updated_at desc);
alter table public.calculation_records enable row level security;
drop policy if exists "Users read own calculation records" on public.calculation_records;
create policy "Users read own calculation records" on public.calculation_records
  for select to authenticated using (auth.uid() = user_id);
drop policy if exists "Users insert own calculation records" on public.calculation_records;
create policy "Users insert own calculation records" on public.calculation_records
  for insert to authenticated with check (auth.uid() = user_id);
drop policy if exists "Users update own calculation records" on public.calculation_records;
create policy "Users update own calculation records" on public.calculation_records
  for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);
drop policy if exists "Users delete own calculation records" on public.calculation_records;
create policy "Users delete own calculation records" on public.calculation_records
  for delete to authenticated using (auth.uid() = user_id);
grant select, insert, update, delete on public.calculation_records to authenticated;
