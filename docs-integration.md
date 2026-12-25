# ProfitLens integration status

## Existing Android application

The current app is a Java Android application (minSdk 26, targetSdk 36, Java 17). It stores calculations in `SharedPreferences`; the current calculator and local export/import flows remain the source of truth until cloud sync is implemented and tested. No existing local records are migrated or deleted by this integration.

## Supabase project

Dedicated project ref: `viiyfnexmxdacoywwedc` (eu-west-1, PostgreSQL 17). The six marketplace monitoring tables are present with RLS enabled: `tracked_products`, `product_snapshots`, `scan_jobs`, `scan_logs`, `ai_recommendations`, `user_notifications`. A seventh table, `calculation_records`, has now been added with per-user RLS policies for calculator cloud sync.

The `profitlens-products` Edge Function is deployed with JWT verification enabled. It supports authenticated list/create/delete operations for a user's tracked products and uses the caller JWT so database RLS remains in force. No service-role key is placed in the mobile application or function source.

## Implemented in Android source (requires device testing)

- Optional Supabase email/password sign-up and sign-in.
- Android Keystore AES-GCM encryption for stored access/refresh tokens.
- Refresh-token flow before cloud sync.
- Manual bidirectional merge of calculator records using record IDs and record dates; local records are not deleted by sign-out.
- Supabase REST calls use only the project's publishable key and the signed-in user's JWT; no service-role key is embedded.
- Privacy policy updated to disclose optional cloud storage.

## Not yet implemented

- Product tracking UI and history charts.
- Marketplace crawling worker and scheduled execution.
- AI analysis provider and recommendation workflow.

## Build and test

`./gradlew :app:compileDebugJavaWithJavac --offline --no-daemon` could not start because the Gradle 8.11.1 distribution is not cached and this environment cannot resolve `services.gradle.org` (`UnknownHostException`). The pure Java calculation test was run independently with `javac` and passed. Auth, token refresh, and cloud sync still require an Android device/emulator test with a real confirmed account.

## Safety constraints

- Keep the existing calculator usable offline.
- Never bundle Supabase service-role credentials in the APK.
- Do not automatically change marketplace prices; recommendations remain user-approved.
- Crawl only where permitted, with per-marketplace adapters, rate limits and clear scan freshness/error states.
