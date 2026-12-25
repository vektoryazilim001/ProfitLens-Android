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
    private static HttpURLConnection open(String path, String method, String token) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        c.setRequestMethod(method); c.setConnectTimeout(15000); c.setReadTimeout(20000);
        c.setRequestProperty("apikey", PUBLISHABLE_KEY); c.setRequestProperty("Accept", "application/json");
        if (token != null) c.setRequestProperty("Authorization", "Bearer " + token);
        return c;
    }
    private static JSONObject request(String path, String method, String token, JSONObject body, String prefer) throws Exception {
        HttpURLConnection c = open(path, method, token);
        if (body != null) { c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json"); if (prefer != null) c.setRequestProperty("Prefer", prefer);
            try (OutputStream out = c.getOutputStream()) { out.write(body.toString().getBytes(StandardCharsets.UTF_8)); } }
        int code = c.getResponseCode(); InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
        String raw = read(in); c.disconnect();
        if (code < 200 || code >= 300) throw new Exception(message(raw, code));
        if (raw == null || raw.trim().isEmpty()) return new JSONObject();
        return new JSONObject(raw);
    }
    private static String read(InputStream in) throws Exception { if (in == null) return ""; try (InputStream src=in; ByteArrayOutputStream out=new ByteArrayOutputStream()) { byte[] b=new byte[4096]; int n; while((n=src.read(b))!=-1)out.write(b,0,n); return out.toString("UTF-8"); } }
    private static String message(String raw, int code) { try { JSONObject j=new JSONObject(raw); String m=j.optString("msg",j.optString("message",j.optString("error_description",j.optString("error",raw)))); return "HTTP "+code+": "+m; } catch(Exception e){return "HTTP "+code+": "+raw;} }
    static JSONObject signIn(String email, String password) throws Exception { return request("/auth/v1/token?grant_type=password","POST",null,credentials(email,password),null); }
    static JSONObject signUp(String email, String password) throws Exception { return request("/auth/v1/signup","POST",null,credentials(email,password),null); }
    static JSONObject refresh(String refreshToken) throws Exception { JSONObject b=new JSONObject(); b.put("refresh_token",refreshToken); return request("/auth/v1/token?grant_type=refresh_token","POST",null,b,null); }
    private static JSONObject credentials(String email,String password) throws Exception { JSONObject b=new JSONObject(); b.put("email",email); b.put("password",password); return b; }
    static JSONArray downloadRecords(String accessToken, String userId) throws Exception {
        String path="/rest/v1/calculation_records?select=record_id,payload&user_id=eq."+userId+"&limit=1000";
        HttpURLConnection c=open(path,"GET",accessToken); int code=c.getResponseCode(); String raw=read(code>=200&&code<300?c.getInputStream():c.getErrorStream()); c.disconnect();
        if(code<200||code>=300)throw new Exception(message(raw,code)); return new JSONArray(raw);
    }
    static void uploadRecords(String accessToken, String userId, JSONArray local) throws Exception {
        for(int i=0;i<local.length();i++){
            JSONObject payload=local.optJSONObject(i); if(payload==null)continue;
            JSONObject row=new JSONObject(); row.put("user_id",userId); row.put("record_id",payload.optString("id")); row.put("payload",payload); row.put("updated_at",new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",java.util.Locale.US).format(new java.util.Date()));
            request("/rest/v1/calculation_records?on_conflict=user_id,record_id","POST",accessToken,row,"resolution=merge-duplicates,return=minimal");
        }
    }
}
