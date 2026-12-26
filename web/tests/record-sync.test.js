import test from "node:test";
import assert from "node:assert/strict";
import { mergeCalculationRecords } from "../record-sync.js";

const oldRecord = { id: "item-1", name: "Old copy", date: 1_798_243_199_000 };
const tombstone = {
  record_id: "item-1",
  payload: oldRecord,
  deleted_at: "2026-12-26T00:00:00.000Z",
  updated_at: "2026-12-26T00:00:00.000Z"
};

test("remote tombstone suppresses an older local cached record", () => {
  assert.deepEqual(mergeCalculationRecords([oldRecord], [tombstone]), []);
});

test("a newer local edit can intentionally recreate a tombstoned record", () => {
  const newer = { ...oldRecord, name: "Updated copy", date: 1_798_243_200_001 };
  assert.deepEqual(mergeCalculationRecords([newer], [tombstone]), [newer]);
});

test("newer remote active payload wins over an older local copy", () => {
  const remote = { ...oldRecord, name: "Cloud copy", date: 1_798_243_200_000 };
  const row = { record_id: remote.id, payload: remote, deleted_at: null, updated_at: "2026-12-26T00:00:00.000Z" };
  assert.deepEqual(mergeCalculationRecords([oldRecord], [row]), [remote]);
});

test("newer local active record wins over an older remote payload", () => {
  const newer = { ...oldRecord, name: "Local edit", date: 1_798_243_200_001 };
  const remote = { ...oldRecord, name: "Cloud copy", date: 1_798_243_200_000 };
  const row = { record_id: remote.id, payload: remote, deleted_at: null, updated_at: "2026-12-26T00:00:00.000Z" };
  assert.deepEqual(mergeCalculationRecords([newer], [row]), [newer]);
});
