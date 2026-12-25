package com.profitlens.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class SyncMergerTest {
    private JSONObject record(String id, long date) throws Exception {
        return new JSONObject().put("id", id).put("date", date).put("name", id);
    }

    private JSONObject remote(String id, JSONObject payload, String deletedAt, String updatedAt) throws Exception {
        return new JSONObject().put("record_id", id).put("payload", payload)
            .put("deleted_at", deletedAt == null ? JSONObject.NULL : deletedAt)
            .put("updated_at", updatedAt);
    }

    @Test
    public void remoteTombstonePreventsOldLocalRecordFromReturning() throws Exception {
        JSONObject old = record("item-1", 1_000L);
        JSONArray local = new JSONArray().put(old);
        JSONArray remote = new JSONArray().put(remote("item-1", new JSONObject(), "2026-12-26T00:00:02Z", "2026-12-26T00:00:02Z"));
        SyncMerger.Result result = SyncMerger.merge(local, new JSONObject(), remote);
        assertEquals(0, result.records.length());
        assertTrue(result.deletedIds.has("item-1"));
    }

    @Test
    public void newerLocalEditCanRecreateADeletedRecord() throws Exception {
        JSONObject newer = record("item-1", 1_800_000_000_000L);
        JSONArray local = new JSONArray().put(newer);
        JSONArray remote = new JSONArray().put(remote("item-1", new JSONObject(), "2026-12-26T00:00:00Z", "2026-12-26T00:00:00Z"));
        SyncMerger.Result result = SyncMerger.merge(local, new JSONObject(), remote);
        assertEquals(1, result.records.length());
        assertFalse(result.deletedIds.has("item-1"));
    }

    @Test
    public void newerRemoteRecordWinsOverOlderLocalCopy() throws Exception {
        JSONObject old = record("item-1", 1_000L);
        JSONObject newer = record("item-1", 2_000L);
        JSONArray local = new JSONArray().put(old);
        JSONArray remote = new JSONArray().put(remote("item-1", newer, null, "2026-12-26T00:00:02Z"));
        SyncMerger.Result result = SyncMerger.merge(local, new JSONObject(), remote);
        assertEquals(2_000L, result.records.getJSONObject(0).getLong("date"));
    }

    @Test
    public void newerLocalRecordWinsOverOlderRemoteCopy() throws Exception {
        JSONObject newer = record("item-1", 2_000L);
        JSONObject old = record("item-1", 1_000L);
        JSONArray local = new JSONArray().put(newer);
        JSONArray remote = new JSONArray().put(remote("item-1", old, null, "2026-12-26T00:00:01Z"));
        SyncMerger.Result result = SyncMerger.merge(local, new JSONObject(), remote);
        assertEquals(2_000L, result.records.getJSONObject(0).getLong("date"));
    }
}
