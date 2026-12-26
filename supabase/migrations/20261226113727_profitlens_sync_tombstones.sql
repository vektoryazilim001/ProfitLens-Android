-- Soft-delete marker for cross-device sync.
-- Tombstones preserve delete intent until every device has synchronized.
alter table public.calculation_records
  add column if not exists deleted_at timestamptz;

create index if not exists calculation_records_user_deleted_idx
  on public.calculation_records(user_id, deleted_at desc)
  where deleted_at is not null;
