-- ProfitLens secure marketplace connections and AI research reports.
create table if not exists public.marketplace_connections (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  marketplace text not null check (marketplace in ('trendyol')),
  supplier_id text not null,
  encrypted_credentials text not null,
  encryption_iv text not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint marketplace_connections_user_marketplace_unique unique (user_id, marketplace)
);

create table if not exists public.research_reports (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  tracked_product_id uuid not null references public.tracked_products(id) on delete cascade,
  marketplace text not null,
  model text not null,
  input_snapshot jsonb not null default '{}'::jsonb,
  report jsonb not null,
  created_at timestamptz not null default now()
);

alter table public.marketplace_connections enable row level security;
alter table public.research_reports enable row level security;

-- Credentials are accessible only to server-side Edge Functions using service_role.
revoke all on public.marketplace_connections from anon, authenticated;
grant all on public.marketplace_connections to service_role;

-- Reports are created server-side; users may only read or delete their own reports.
drop policy if exists "users read own research reports" on public.research_reports;
create policy "users read own research reports" on public.research_reports
  for select to authenticated using ((select auth.uid()) = user_id);
drop policy if exists "users delete own research reports" on public.research_reports;
create policy "users delete own research reports" on public.research_reports
  for delete to authenticated using ((select auth.uid()) = user_id);
revoke all on public.research_reports from anon, authenticated;
grant select, delete on public.research_reports to authenticated;
grant all on public.research_reports to service_role;

create table if not exists public.competitor_observations (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  tracked_product_id uuid not null references public.tracked_products(id) on delete cascade,
  marketplace text not null,
  price numeric(14,2) not null check (price > 0),
  currency text not null default 'TRY' check (currency in ('TRY','USD','EUR','GBP')),
  source_url text,
  source_type text not null default 'manual' check (source_type in ('manual','licensed_api')),
  observed_at timestamptz not null default now(),
  created_at timestamptz not null default now()
);

alter table public.competitor_observations enable row level security;
drop policy if exists "users read own competitor observations" on public.competitor_observations;
create policy "users read own competitor observations" on public.competitor_observations
  for select to authenticated using ((select auth.uid()) = user_id);
drop policy if exists "users insert own competitor observations" on public.competitor_observations;
create policy "users insert own competitor observations" on public.competitor_observations
  for insert to authenticated with check ((select auth.uid()) = user_id);
drop policy if exists "users delete own competitor observations" on public.competitor_observations;
create policy "users delete own competitor observations" on public.competitor_observations
  for delete to authenticated using ((select auth.uid()) = user_id);
revoke all on public.competitor_observations from anon, authenticated;
grant select, insert, delete on public.competitor_observations to authenticated;
grant all on public.competitor_observations to service_role;

create index if not exists competitor_observations_product_date_idx
  on public.competitor_observations(tracked_product_id, observed_at desc);
create index if not exists competitor_observations_user_date_idx
  on public.competitor_observations(user_id, observed_at desc);

create index if not exists research_reports_user_created_idx
  on public.research_reports(user_id, created_at desc);
create index if not exists research_reports_product_created_idx
  on public.research_reports(tracked_product_id, created_at desc);
