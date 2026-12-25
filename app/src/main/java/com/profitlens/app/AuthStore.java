package com.profitlens.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONObject;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.security.KeyStore;

/** Stores Supabase session tokens encrypted with an Android Keystore AES-GCM key. */
final class AuthStore {
    private static final String ALIAS = "profitlens_session_key_v1";
    private static final Object SESSION_LOCK = new Object();
    private final SharedPreferences prefs;
    AuthStore(Context context) { prefs = context.getSharedPreferences("profitlens_secure", Context.MODE_PRIVATE); }

    void save(String access, String refresh, String userId, String email) throws Exception {
        synchronized (SESSION_LOCK) {
            JSONObject data = new JSONObject(); data.put("access", access); data.put("refresh", refresh);
            data.put("user_id", userId); data.put("email", email == null ? "" : email);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] encrypted = cipher.doFinal(data.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] iv = cipher.getIV();
            prefs.edit().putString("session", Base64.encodeToString(iv, Base64.NO_WRAP) + "." + Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply();
        }
    }
    JSONObject load() {
        synchronized (SESSION_LOCK) { return loadUnlocked(); }
    }
    private JSONObject loadUnlocked() {
        try {
            String value = prefs.getString("session", null); if (value == null) return null;
            String[] parts = value.split("\\.", 2); if (parts.length != 2) return null;
            byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP), encrypted = Base64.decode(parts[1], Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
            return new JSONObject(new String(cipher.doFinal(encrypted), java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) { return null; }
    }
    void clear() { synchronized (SESSION_LOCK) { prefs.edit().remove("session").apply(); } }

    /** Serializes refresh-token rotation across activities to avoid reusing a rotated token. */
    JSONObject refreshSession() throws Exception {
        synchronized (SESSION_LOCK) {
            JSONObject current = loadUnlocked();
            if (current == null) throw new Exception("No authenticated session");
            JSONObject fresh = SupabaseApi.refresh(current.getString("refresh"));
            String access = fresh.getString("access_token");
            String refresh = fresh.optString("refresh_token", current.getString("refresh"));
            JSONObject user = fresh.optJSONObject("user");
            String userId = user == null ? current.getString("user_id") : user.optString("id", current.getString("user_id"));
            save(access, refresh, userId, current.optString("email"));
            return fresh;
        }
    }
    private SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore"); store.load(null);
        if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build());
        return generator.generateKey();
    }
}
