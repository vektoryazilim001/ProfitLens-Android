-- Read-only verification for the new ProfitLens research and seller-credential tables.
do $$
begin
  if not coalesce((select relrowsecurity from pg_class c join pg_namespace n on n.oid=c.relnamespace
    where n.nspname='public' and c.relname='marketplace_connections'), false) then
    raise exception 'RLS is not enabled on marketplace_connections';
  end if;
  if not coalesce((select relrowsecurity from pg_class c join pg_namespace n on n.oid=c.relnamespace
    where n.nspname='public' and c.relname='research_reports'), false) then
    raise exception 'RLS is not enabled on research_reports';
  end if;
  if has_table_privilege('anon','public.marketplace_connections','SELECT')
     or has_table_privilege('authenticated','public.marketplace_connections','SELECT')
     or has_table_privilege('anon','public.marketplace_connections','INSERT')
     or has_table_privilege('authenticated','public.marketplace_connections','INSERT') then
    raise exception 'API roles can directly access encrypted marketplace credentials';
  end if;
  if not has_table_privilege('authenticated','public.research_reports','SELECT') then
    raise exception 'authenticated cannot read its own research reports';
  end if;
  if has_table_privilege('anon','public.research_reports','SELECT') then
    raise exception 'anon can read research reports';
  end if;

  if not coalesce((select relrowsecurity from pg_class c join pg_namespace n on n.oid=c.relnamespace
    where n.nspname='public' and c.relname='competitor_observations'), false) then
    raise exception 'RLS is not enabled on competitor_observations';
  end if;
  if not has_table_privilege('authenticated','public.competitor_observations','SELECT')
     or not has_table_privilege('authenticated','public.competitor_observations','INSERT') then
    raise exception 'authenticated lacks expected competitor observation access';
  end if;
  if has_table_privilege('anon','public.competitor_observations','SELECT') then
    raise exception 'anon can read competitor observations';
  end if;
end;
$$;
