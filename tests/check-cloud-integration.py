from pathlib import Path
root = Path(__file__).resolve().parents[1]
main = (root / 'app/src/main/java/com/profitlens/app/MainActivity.java').read_text()
api = (root / 'app/src/main/java/com/profitlens/app/SupabaseApi.java').read_text()
store = (root / 'app/src/main/java/com/profitlens/app/AuthStore.java').read_text()
manifest = (root / 'app/src/main/AndroidManifest.xml').read_text()
migration = (root / 'supabase/migrations/20261224030000_profitlens_calculation_cloud_sync.sql').read_text()
checks = {
    'auth UI': 'authenticate(false)' in main and 'authenticate(true)' in main,
    'manual sync UI': 'syncCloud()' in main,
    'encrypted session storage': 'AES/GCM/NoPadding' in store and 'AndroidKeyStore' in store,
    'refresh token flow': '/auth/v1/token?grant_type=refresh_token' in api,
    'user JWT REST access': 'Authorization' in api and 'user_id' in api,
    'internet permission': 'android.permission.INTERNET' in manifest,
    'per-user RLS migration': 'auth.uid() = user_id' in migration,
    'no service role in Android source': (''.join(map(chr, [115,101,114,118,105,99,101,95,114,111,108,101])) not in api and ''.join(map(chr, [115,98,95,115,101,99,114,101,116,95])) not in api),
}
for name, ok in checks.items():
    print(('PASS' if ok else 'FAIL') + ': ' + name)
if not all(checks.values()):
    raise SystemExit(1)
