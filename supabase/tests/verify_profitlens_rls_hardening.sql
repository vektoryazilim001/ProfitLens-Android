-- Read-only post-migration verification for ProfitLens.
-- Run in Supabase SQL Editor after applying the reviewed migration set.
do $$
declare
  t text;
  expected_tables text[] := array[
    'tracked_products','product_snapshots','scan_jobs','scan_logs',
    'ai_recommendations','user_notifications','calculation_records'
  ];
begin
  foreach t in array expected_tables loop
    if not coalesce((
      select c.relrowsecurity
      from pg_class c
      join pg_namespace n on n.oid = c.relnamespace
      where n.nspname = 'public' and c.relname = t
    ), false) then
      raise exception 'RLS is not enabled on public.%', t;
    end if;

    if has_table_privilege('anon', format('public.%I', t), 'TRUNCATE')
       or has_table_privilege('anon', format('public.%I', t), 'REFERENCES')
       or has_table_privilege('anon', format('public.%I', t), 'TRIGGER')
       or has_table_privilege('anon', format('public.%I', t), 'MAINTAIN') then
      raise exception 'anon retains an unnecessary table privilege on public.%', t;
    end if;

    if has_table_privilege('authenticated', format('public.%I', t), 'TRUNCATE')
       or has_table_privilege('authenticated', format('public.%I', t), 'REFERENCES')
       or has_table_privilege('authenticated', format('public.%I', t), 'TRIGGER')
       or has_table_privilege('authenticated', format('public.%I', t), 'MAINTAIN') then
      raise exception 'authenticated retains an unnecessary table privilege on public.%', t;
    end if;
  end loop;

  if has_function_privilege('anon', 'public.rls_auto_enable()', 'EXECUTE')
     or has_function_privilege('authenticated', 'public.rls_auto_enable()', 'EXECUTE') then
    raise exception 'rls_auto_enable is still executable by an API role';
  end if;

  if not exists (
    select 1 from pg_event_trigger
    where evtname = 'ensure_rls' and evtenabled = 'O'
  ) then
    raise exception 'ensure_rls event trigger is not enabled';
  end if;

  if not exists (
    select 1 from information_schema.columns
    where table_schema = 'public'
      and table_name = 'calculation_records'
      and column_name = 'deleted_at'
      and data_type = 'timestamp with time zone'
  ) then
    raise exception 'calculation_records.deleted_at is missing';
  end if;
end;
$$;

-- Expected authenticated DML surface; RLS continues to restrict rows by auth.uid().
select
  has_table_privilege('authenticated', 'public.calculation_records', 'SELECT') as calculation_select,
  has_table_privilege('authenticated', 'public.calculation_records', 'INSERT') as calculation_insert,
  has_table_privilege('authenticated', 'public.calculation_records', 'UPDATE') as calculation_update,
  has_table_privilege('authenticated', 'public.calculation_records', 'DELETE') as calculation_delete,
  has_table_privilege('authenticated', 'public.tracked_products', 'SELECT') as tracked_products_select,
  has_table_privilege('authenticated', 'public.tracked_products', 'INSERT') as tracked_products_insert,
  has_table_privilege('authenticated', 'public.tracked_products', 'UPDATE') as tracked_products_update,
  has_table_privilege('authenticated', 'public.tracked_products', 'DELETE') as tracked_products_delete;
