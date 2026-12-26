package com.profitlens.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.LinkedHashMap;
import java.util.Iterator;
import java.util.Map;

/** Deterministic local/cloud merge with retained delete markers. */
final class SyncMerger {
    private SyncMerger() {}

    static final class Result {
        final JSONArray records;
        final JSONObject deletedIds;
        Result(JSONArray records, JSONObject deletedIds) {
            this.records = records;
            this.deletedIds = deletedIds;
        }
    }

    static Result merge(JSONArray localRecords, JSONObject localDeleted, JSONArray remoteRows) throws Exception {
        LinkedHashMap<String, JSONObject> merged = new LinkedHashMap<>();
        JSONObject tombstones = new JSONObject(localDeleted.toString());

        for (int i = 0; i < remoteRows.length(); i++) {
            JSONObject row = remoteRows.optJSONObject(i);
            if (row == null) continue;
            String id = row.optString("record_id");
            if (id.isEmpty()) continue;
            String deletedAt = row.optString("deleted_at", "");
            if (!deletedAt.isEmpty() && !"null".equals(deletedAt)) {
                long stamp = parseIso(deletedAt);
                if (stamp <= 0) stamp = parseIso(row.optString("updated_at", ""));
                long old = tombstones.optLong(id, Long.MIN_VALUE);
                if (stamp > old) tombstones.put(id, stamp);
                merged.remove(id);
            } else {
                JSONObject payload = row.optJSONObject("payload");
                if (payload == null || payload.length() == 0) continue;
                long remoteStamp = payload.optLong("date", parseIso(row.optString("updated_at", "")));
                long deletedStamp = tombstones.optLong(id, Long.MIN_VALUE);
                if (remoteStamp > deletedStamp) {
                    tombstones.remove(id);
                    merged.put(id, payload);
                }
            }
        }

        for (int i = 0; i < localRecords.length(); i++) {
            JSONObject local = localRecords.optJSONObject(i);
            if (local == null) continue;
            String id = local.optString("id");
            if (id.isEmpty()) continue;
            long localStamp = local.optLong("date", 0L);
            long deletedStamp = tombstones.optLong(id, Long.MIN_VALUE);
            if (localStamp > deletedStamp) {
                tombstones.remove(id);
                JSONObject remoteItem = merged.get(id);
                if (remoteItem == null || localStamp >= remoteItem.optLong("date", 0L)) merged.put(id, local);
            } else if (deletedStamp != Long.MIN_VALUE) {
                merged.remove(id);
            }
        }

        JSONArray result = new JSONArray();
        for (Map.Entry<String, JSONObject> entry : merged.entrySet()) result.put(entry.getValue());
        return new Result(result, tombstones);
    }

    private static long parseIso(String value) {
        try { return java.time.Instant.parse(value).toEpochMilli(); }
        catch (Exception e) { return 0L; }
    }
}
