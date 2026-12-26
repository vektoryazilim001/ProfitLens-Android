-- ProfitLens least-privilege hardening.
-- Keep normal authenticated DML grants and all RLS policies intact.
-- Remove only privileges that are not needed by the Android client or Edge Function.
revoke truncate, references, trigger, maintain
  on all tables in schema public from anon, authenticated;

alter default privileges for role postgres in schema public
  revoke truncate, references, trigger, maintain on tables from anon, authenticated;

-- Prevent newly created postgres-owned public functions from being callable by API roles
-- unless a later migration explicitly grants execution.
alter default privileges for role postgres in schema public
  revoke execute on functions from public, anon, authenticated;

-- This function is only an internal event-trigger target. The event trigger itself remains
-- enabled; API roles must not be able to invoke the SECURITY DEFINER function through RPC.
revoke all on function public.rls_auto_enable() from public, anon, authenticated;

-- Keep the same ownership predicate while allowing PostgreSQL to init-plan auth.uid().
drop policy if exists "Users read own calculation records" on public.calculation_records;
create policy "Users read own calculation records" on public.calculation_records
  for select to authenticated using ((select auth.uid()) = user_id);

drop policy if exists "Users insert own calculation records" on public.calculation_records;
create policy "Users insert own calculation records" on public.calculation_records
  for insert to authenticated with check ((select auth.uid()) = user_id);

drop policy if exists "Users update own calculation records" on public.calculation_records;
create policy "Users update own calculation records" on public.calculation_records
  for update to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

drop policy if exists "Users delete own calculation records" on public.calculation_records;
create policy "Users delete own calculation records" on public.calculation_records
  for delete to authenticated using ((select auth.uid()) = user_id);
