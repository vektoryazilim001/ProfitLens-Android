-- Recovered from the live ProfitLens database catalog on 2026-12-26.
-- Foreign-key lookup indexes originally recorded in migration 20261223235034.
create index if not exists ai_recommendations_tracked_product_id_idx
  on public.ai_recommendations(tracked_product_id);
create index if not exists product_snapshots_user_id_idx
  on public.product_snapshots(user_id);
create index if not exists scan_jobs_tracked_product_id_idx
  on public.scan_jobs(tracked_product_id);
create index if not exists scan_jobs_user_id_idx
  on public.scan_jobs(user_id);
create index if not exists scan_logs_scan_job_id_idx
  on public.scan_logs(scan_job_id);
create index if not exists scan_logs_tracked_product_id_idx
  on public.scan_logs(tracked_product_id);
create index if not exists scan_logs_user_created_idx
  on public.scan_logs(user_id, created_at desc);
