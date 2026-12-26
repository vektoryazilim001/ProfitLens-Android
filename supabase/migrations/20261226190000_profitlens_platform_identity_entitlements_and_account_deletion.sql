-- ProfitLens platform identity, entitlements, saved product calculations, and account deletion.
-- Additive migration: existing calculation, monitoring, and marketplace data is preserved.

create table if not exists public.profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  display_name text,
  locale text not null default 'tr-TR',
  preferred_currency text not null default 'TRY'
    check (preferred_currency in ('TRY', 'USD', 'EUR', 'GBP')),
  preferred_theme text not null default 'system'
    check (preferred_theme in ('system', 'light', 'dark')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint profiles_display_name_length check (display_name is null or char_length(display_name) <= 120)
);

create table if not exists public.subscriptions (
  user_id uuid primary key references auth.users(id) on delete cascade,
  status text not null default 'free'
    check (status in ('free', 'pro', 'expired')),
  source_platform text
    check (source_platform is null or source_platform in ('web', 'google_play')),
  billing_provider text
    check (billing_provider is null or billing_provider in ('stripe', 'google_play', 'manual')),
  provider_customer_id text,
  provider_subscription_id text,
  purchase_token_hash text,
  product_id text,
  current_period_start timestamptz,
  current_period_end timestamptz,
  cancel_at_period_end boolean not null default false,
  last_verified_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint subscriptions_period_order check (
    current_period_start is null or current_period_end is null or current_period_start <= current_period_end
  ),
  constraint subscriptions_provider_identity check (status <> 'pro' or source_platform is not null)
);

create unique index if not exists subscriptions_provider_subscription_unique
  on public.subscriptions (billing_provider, provider_subscription_id)
  where provider_subscription_id is not null;

create table if not exists public.saved_products (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  product_name text not null,
  product_code text,
  marketplace text,
  currency text not null default 'TRY' check (currency in ('TRY', 'USD', 'EUR', 'GBP')),
  unit_cost numeric(14,2) not null default 0 check (unit_cost >= 0),
  sale_price numeric(14,2) not null default 0 check (sale_price >= 0),
  commission_percent numeric(7,4) not null default 0 check (commission_percent between 0 and 100),
  shipping_cost numeric(14,2) not null default 0 check (shipping_cost >= 0),
  advertising_cost numeric(14,2) not null default 0 check (advertising_cost >= 0),
  tax_share_percent numeric(7,4) not null default 0 check (tax_share_percent between 0 and 100),
  other_costs numeric(14,2) not null default 0 check (other_costs >= 0),
  return_reserve_mode text not null default 'percent' check (return_reserve_mode in ('percent', 'fixed')),
  return_reserve_value numeric(14,4) not null default 0 check (return_reserve_value >= 0),
  vat_mode text not null default 'excluded' check (vat_mode in ('included', 'excluded')),
  vat_rate_percent numeric(7,4) not null default 20 check (vat_rate_percent between 0 and 100),
  quantity integer not null default 1 check (quantity between 1 and 1000000),
  calculation_snapshot jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint saved_products_name_length check (char_length(btrim(product_name)) between 1 and 180)
);

create index if not exists saved_products_user_updated_idx on public.saved_products (user_id, updated_at desc);

create table if not exists public.account_deletion_requests (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null,
  status text not null default 'pending' check (status in ('pending', 'processing', 'completed', 'failed')),
  requested_at timestamptz not null default now(),
  processed_at timestamptz,
  failure_code text,
  constraint account_deletion_failure_code_length check (failure_code is null or char_length(failure_code) <= 80)
);

create index if not exists account_deletion_requests_pending_idx
  on public.account_deletion_requests (requested_at) where status in ('pending', 'processing');

alter table public.profiles enable row level security;
alter table public.subscriptions enable row level security;
alter table public.saved_products enable row level security;
alter table public.account_deletion_requests enable row level security;

drop policy if exists "profiles select own" on public.profiles;
create policy "profiles select own" on public.profiles for select to authenticated
  using ((select auth.uid()) = user_id);
drop policy if exists "profiles update own" on public.profiles;
create policy "profiles update own" on public.profiles for update to authenticated
  using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);

drop policy if exists "subscriptions select own" on public.subscriptions;
create policy "subscriptions select own" on public.subscriptions for select to authenticated
  using ((select auth.uid()) = user_id);

drop policy if exists "saved products manage own" on public.saved_products;
create policy "saved products manage own" on public.saved_products for all to authenticated
  using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);

drop policy if exists "account deletion requests insert own" on public.account_deletion_requests;
create policy "account deletion requests insert own" on public.account_deletion_requests for insert to authenticated
  with check ((select auth.uid()) = user_id);

drop policy if exists "marketplace connections deny client access" on public.marketplace_connections;
create policy "marketplace connections deny client access" on public.marketplace_connections for all to authenticated
  using (false) with check (false);

revoke all on public.profiles from anon, authenticated;
revoke all on public.subscriptions from anon, authenticated;
revoke all on public.saved_products from anon, authenticated;
revoke all on public.account_deletion_requests from anon, authenticated;
grant select on public.profiles to authenticated;
grant update (display_name, locale, preferred_currency, preferred_theme, updated_at) on public.profiles to authenticated;
grant select on public.subscriptions to authenticated;
grant select, insert, update, delete on public.saved_products to authenticated;
grant insert on public.account_deletion_requests to authenticated;
grant all on public.profiles to service_role;
grant all on public.subscriptions to service_role;
grant all on public.saved_products to service_role;
grant all on public.account_deletion_requests to service_role;

create or replace function public.set_updated_at()
returns trigger language plpgsql set search_path = ''
as $$
begin
  new.updated_at := pg_catalog.now();
  return new;
end;
$$;
revoke all on function public.set_updated_at() from public, anon, authenticated;

drop trigger if exists profiles_set_updated_at on public.profiles;
create trigger profiles_set_updated_at before update on public.profiles
  for each row execute function public.set_updated_at();
drop trigger if exists saved_products_set_updated_at on public.saved_products;
create trigger saved_products_set_updated_at before update on public.saved_products
  for each row execute function public.set_updated_at();
drop trigger if exists subscriptions_set_updated_at on public.subscriptions;
create trigger subscriptions_set_updated_at before update on public.subscriptions
  for each row execute function public.set_updated_at();

create or replace function public.handle_new_profitlens_user()
returns trigger language plpgsql security definer set search_path = ''
as $$
declare
  safe_display_name text;
begin
  safe_display_name := nullif(
    pg_catalog.left(pg_catalog.btrim(coalesce(new.raw_user_meta_data ->> 'full_name', new.raw_user_meta_data ->> 'name', '')), 120),
    ''
  );
  insert into public.profiles (user_id, display_name) values (new.id, safe_display_name)
    on conflict (user_id) do nothing;
  insert into public.subscriptions (user_id, status) values (new.id, 'free')
    on conflict (user_id) do nothing;
  return new;
end;
$$;
revoke all on function public.handle_new_profitlens_user() from public, anon, authenticated;

drop trigger if exists on_auth_user_created_profitlens on auth.users;
create trigger on_auth_user_created_profitlens after insert on auth.users
  for each row execute function public.handle_new_profitlens_user();

insert into public.profiles (user_id, display_name)
select u.id, nullif(pg_catalog.left(pg_catalog.btrim(coalesce(u.raw_user_meta_data ->> 'full_name', u.raw_user_meta_data ->> 'name', '')), 120), '')
from auth.users u on conflict (user_id) do nothing;
insert into public.subscriptions (user_id, status)
select u.id, 'free' from auth.users u on conflict (user_id) do nothing;

create or replace function public.request_account_deletion()
returns uuid language plpgsql security invoker set search_path = ''
as $$
declare
  current_user_id uuid;
  request_id uuid;
begin
  current_user_id := auth.uid();
  if current_user_id is null then raise exception 'Authentication required'; end if;
  insert into public.account_deletion_requests (user_id) values (current_user_id) returning id into request_id;
  return request_id;
end;
$$;
revoke all on function public.request_account_deletion() from public, anon;
grant execute on function public.request_account_deletion() to authenticated;

revoke all on public.marketplace_connections from anon, authenticated;
grant all on public.marketplace_connections to service_role;
