-- Read-only verification for ProfitLens platform identity and access controls.
do $$
declare
  table_name text;
  expected_tables text[] := array['profiles','subscriptions','saved_products','account_deletion_requests','marketplace_connections'];
begin
  foreach table_name in array expected_tables loop
    if not coalesce((
      select c.relrowsecurity
      from pg_class c join pg_namespace n on n.oid=c.relnamespace
      where n.nspname='public' and c.relname=table_name
    ), false) then
      raise exception 'RLS is not enabled on public.%', table_name;
    end if;
  end loop;

  if has_table_privilege('authenticated','public.subscriptions','INSERT')
     or has_table_privilege('authenticated','public.subscriptions','UPDATE')
     or has_table_privilege('authenticated','public.subscriptions','DELETE') then
    raise exception 'Authenticated clients can mutate subscription entitlements';
  end if;

  if has_table_privilege('authenticated','public.marketplace_connections','SELECT')
     or has_table_privilege('authenticated','public.marketplace_connections','INSERT')
     or has_table_privilege('authenticated','public.marketplace_connections','UPDATE')
     or has_table_privilege('authenticated','public.marketplace_connections','DELETE') then
    raise exception 'Authenticated clients can access encrypted marketplace credentials';
  end if;

  if has_function_privilege('anon','public.request_account_deletion()','EXECUTE') then
    raise exception 'Anonymous role can request account deletion';
  end if;

  if not exists (
    select 1 from pg_trigger
    where tgname='on_auth_user_created_profitlens' and not tgisinternal
  ) then
    raise exception 'Auth user bootstrap trigger is missing';
  end if;
end;
$$;

select
  has_table_privilege('authenticated','public.profiles','SELECT') as profile_select,
  has_table_privilege('authenticated','public.profiles','UPDATE') as profile_update,
  has_table_privilege('authenticated','public.subscriptions','SELECT') as subscription_select,
  has_table_privilege('authenticated','public.saved_products','SELECT') as saved_products_select,
  has_table_privilege('authenticated','public.saved_products','INSERT') as saved_products_insert,
  has_table_privilege('authenticated','public.saved_products','UPDATE') as saved_products_update,
  has_table_privilege('authenticated','public.saved_products','DELETE') as saved_products_delete;
