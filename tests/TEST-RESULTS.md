# ProfitLens test results

## Passed
- `tests/run-manual.sh`: `ProfitMath tests passed`.
- Android manifest and backup-rule XML files parse successfully.
- Supabase `calculation_records` table exists and RLS is enabled.
- Verified four authenticated-only RLS policies: SELECT, INSERT, UPDATE and DELETE each require `auth.uid() = user_id`.
- Verified the project exposes a publishable API key for the Android client; no service-role or secret key is included in Android source.

## Blocked / pending device test
- Android Gradle compilation could not start because Gradle 8.11.1 is not cached and this environment cannot resolve `services.gradle.org` (`UnknownHostException`).
- Email signup, email confirmation, sign-in, refresh-token rotation and bidirectional cloud sync have not yet been exercised on a real Android device/emulator with a real account.
- Product crawling is not implemented. Marketplace pages and terms vary; the deployed product API currently handles authenticated tracking records only.

## Existing project security notice
- Supabase security checks still report the pre-existing `public.rls_auto_enable()` SECURITY DEFINER function as executable by `anon` and `authenticated`. It was not modified as part of this change because it is pre-existing project automation and needs a separate impact review.
