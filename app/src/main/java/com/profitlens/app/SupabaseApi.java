package com.profitlens.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Minimal Supabase Auth + PostgREST client. Only the publishable key is embedded. */
final class SupabaseApi {
    static final String BASE = "https://viiyfnexmxdacoywwedc.supabase.co";
    static final String PUBLISHABLE_KEY = "sb_publishable_RntdU5tnK7YcCQCP7kROKw_Nyprkue0";
    private static final int PAGE_SIZE = 500;
    private static final int BATCH_SIZE = 100;

    private static HttpURLConnection open(String path, String method, String token) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setRequestProperty("apikey", PUBLISHABLE_KEY);
        c.setRequestProperty("Accept", "application/json");
        if (token != null) c.setRequestProperty("Authorization", "Bearer " + token);
        return c;
    }

    private static String requestRaw(String path, String method, String token, String body, String prefer) throws Exception {
        HttpURLConnection c = open(path, method, token);
        try {
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                if (prefer != null) c.setRequestProperty("Prefer", prefer);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = c.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            String raw = read(in);
            if (code < 200 || code >= 300) throw new Exception(message(raw, code));
            return raw == null ? "" : raw;
        } finally {
            c.disconnect();
        }
    }

    private static JSONObject request(String path, String method, String token, JSONObject body, String prefer) throws Exception {
        String raw = requestRaw(path, method, token, body == null ? null : body.toString(), prefer);
        if (raw.trim().isEmpty()) return new JSONObject();
        return new JSONObject(raw);
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) return "";
        try (InputStream src = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[4096];
            int n;
            while ((n = src.read(b)) != -1) out.write(b, 0, n);
            return out.toString("UTF-8");
        }
    }

    private static String message(String raw, int code) {
        try {
            JSONObject j = new JSONObject(raw);
            String m = j.optString("msg", j.optString("message",
                j.optString("error_description", j.optString("error", raw))));
            return "HTTP " + code + ": " + m;
        } catch (Exception e) {
            return "HTTP " + code + ": " + raw;
        }
    }

    static JSONObject signIn(String email, String password) throws Exception {
        return request("/auth/v1/token?grant_type=password", "POST", null, credentials(email, password), null);
    }

    static JSONObject signUp(String email, String password) throws Exception {
        return request("/auth/v1/signup", "POST", null, credentials(email, password), null);
    }

    static JSONObject refresh(String refreshToken) throws Exception {
        JSONObject b = new JSONObject();
        b.put("refresh_token", refreshToken);
        return request("/auth/v1/token?grant_type=refresh_token", "POST", null, b, null);
    }

    static void recoverPassword(String email) throws Exception {
        JSONObject b = new JSONObject();
        b.put("email", email);
        requestRaw("/auth/v1/recover", "POST", null, b.toString(), null);
    }

    static void signOut(String accessToken) throws Exception {
        requestRaw("/auth/v1/logout?scope=local", "POST", accessToken, null, null);
    }

    private static JSONObject credentials(String email, String password) throws Exception {
        JSONObject b = new JSONObject();
        b.put("email", email);
        b.put("password", password);
        return b;
    }

    /** Reads every page so a user's cloud history is not silently capped at 1,000 rows. */
    static JSONArray downloadRecords(String accessToken, String userId) throws Exception {
        JSONArray all = new JSONArray();
        int offset = 0;
        while (true) {
            String path = "/rest/v1/calculation_records?select=record_id,payload,updated_at,deleted_at"
                + "&user_id=eq." + userId
                + "&order=record_id.asc&limit=" + PAGE_SIZE + "&offset=" + offset;
            String raw = requestRaw(path, "GET", accessToken, null, null);
            JSONArray page = new JSONArray(raw);
            for (int i = 0; i < page.length(); i++) all.put(page.getJSONObject(i));
            if (page.length() < PAGE_SIZE) break;
            offset += PAGE_SIZE;
        }
        return all;
    }

    /** Uses bounded bulk upserts instead of one HTTP request per saved calculation. */
    static void uploadRows(String accessToken, JSONArray rows) throws Exception {
        for (int start = 0; start < rows.length(); start += BATCH_SIZE) {
            JSONArray batch = new JSONArray();
            int end = Math.min(start + BATCH_SIZE, rows.length());
            for (int i = start; i < end; i++) batch.put(rows.getJSONObject(i));
            requestRaw("/rest/v1/calculation_records?on_conflict=user_id,record_id",
                "POST", accessToken, batch.toString(),
                "resolution=merge-duplicates,return=minimal");
        }
    }
}
