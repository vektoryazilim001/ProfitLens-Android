-- Recovered from the live ProfitLens database catalog on 2026-12-26.
-- This restores the missing historical migration source; it does not alter the live database.
create table if not exists public.tracked_products (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  marketplace text not null,
  product_url text not null,
  external_product_id text,
  title text,
  image_url text,
  current_price numeric check (current_price is null or current_price >= 0),
  currency text not null default 'TRY' check (currency in ('TRY', 'USD', 'EUR', 'GBP')),
  in_stock boolean,
  is_active boolean not null default true,
  scan_interval_hours integer not null default 24 check (scan_interval_hours between 1 and 168),
  last_scanned_at timestamptz,
  next_scan_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint tracked_products_user_id_product_url_key unique (user_id, product_url)
);

create table if not exists public.product_snapshots (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  tracked_product_id uuid not null references public.tracked_products(id) on delete cascade,
  price numeric check (price is null or price >= 0),
  currency text not null default 'TRY' check (currency in ('TRY', 'USD', 'EUR', 'GBP')),
  in_stock boolean,
  title text,
  seller_name text,
  source_url text not null,
  captured_at timestamptz not null default now(),
  raw_data jsonb not null default '{}'::jsonb
);

create table if not exists public.scan_jobs (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  tracked_product_id uuid not null references public.tracked_products(id) on delete cascade,
  status text not null default 'queued' check (status in ('queued', 'running', 'succeeded', 'failed', 'cancelled')),
  scheduled_for timestamptz not null default now(),
  started_at timestamptz,
  finished_at timestamptz,
  attempts integer not null default 0 check (attempts >= 0),
  error_code text,
  error_message text,
  created_at timestamptz not null default now()
);

create table if not exists public.scan_logs (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  tracked_product_id uuid references public.tracked_products(id) on delete cascade,
  scan_job_id uuid references public.scan_jobs(id) on delete set null,
  level text not null default 'info' check (level in ('info', 'warning', 'error')),
  message text not null,
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

create table if not exists public.ai_recommendations (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  tracked_product_id uuid not null references public.tracked_products(id) on delete cascade,
  recommendation_type text not null check (recommendation_type in ('price_change', 'margin_alert', 'competitor_change', 'listing_optimization', 'general')),
  title text not null,
  explanation text not null,
  suggested_price numeric check (suggested_price is null or suggested_price >= 0),
  currency text not null default 'TRY' check (currency in ('TRY', 'USD', 'EUR', 'GBP')),
  confidence numeric check (confidence is null or (confidence >= 0 and confidence <= 1)),
  evidence jsonb not null default '{}'::jsonb,
  status text not null default 'new' check (status in ('new', 'seen', 'dismissed', 'applied')),
  created_at timestamptz not null default now()
);

create table if not exists public.user_notifications (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  notification_type text not null,
  title text not null,
  body text not null,
  data jsonb not null default '{}'::jsonb,
  read_at timestamptz,
  created_at timestamptz not null default now()
);

alter table public.tracked_products enable row level security;
alter table public.product_snapshots enable row level security;
alter table public.scan_jobs enable row level security;
alter table public.scan_logs enable row level security;
alter table public.ai_recommendations enable row level security;
alter table public.user_notifications enable row level security;

create policy "users manage own tracked products" on public.tracked_products
  for all to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

create policy "users read own snapshots" on public.product_snapshots
  for select to authenticated
  using ((select auth.uid()) = user_id);

create policy "users read own scan jobs" on public.scan_jobs
  for select to authenticated
  using ((select auth.uid()) = user_id);

create policy "users read own scan logs" on public.scan_logs
  for select to authenticated
  using ((select auth.uid()) = user_id);

create policy "users read own recommendations" on public.ai_recommendations
  for select to authenticated
  using ((select auth.uid()) = user_id);

create policy "users update own recommendation status" on public.ai_recommendations
  for update to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

create policy "users read own notifications" on public.user_notifications
  for select to authenticated
  using ((select auth.uid()) = user_id);

create policy "users update own notifications" on public.user_notifications
  for update to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

grant select, insert, update, delete on public.tracked_products to authenticated;
grant select on public.product_snapshots, public.scan_jobs, public.scan_logs to authenticated;
grant select, update on public.ai_recommendations, public.user_notifications to authenticated;
grant all privileges on public.tracked_products, public.product_snapshots, public.scan_jobs,
  public.scan_logs, public.ai_recommendations, public.user_notifications to service_role;

create index if not exists tracked_products_due_idx
  on public.tracked_products(next_scan_at) where is_active = true;
create index if not exists product_snapshots_product_captured_idx
  on public.product_snapshots(tracked_product_id, captured_at desc);
create index if not exists scan_jobs_queue_idx
  on public.scan_jobs(status, scheduled_for);
create index if not exists ai_recommendations_user_created_idx
  on public.ai_recommendations(user_id, created_at desc);
create index if not exists user_notifications_unread_idx
  on public.user_notifications(user_id, created_at desc) where read_at is null;
