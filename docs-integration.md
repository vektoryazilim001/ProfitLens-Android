# ProfitLens integration status

## Android application

The project is a native Java Android application (minSdk 26, targetSdk 36, Java 17). The app keeps calculation records in account-scoped local storage; local calculation and export/import flows remain available offline after sign-in. Legacy local records are migrated once to the first account that signs in. Other accounts use separate local stores.

Implemented in the current Android source:
- Full-screen native sign-in and account-creation screen.
- Email/password, PKCE email verification, password recovery, and Google OAuth callback handling.
- Android Keystore AES-GCM encryption for stored access/refresh tokens.
- Per-user local record partitioning.
- Bidirectional calculator cloud sync using record IDs, timestamps, and deletion tombstones; automatic sync after saves and on app resume, plus manual sync.
- Product tracking UI for supported marketplace links.
- Trendyol seller connection UI for supplier ID, API key, and API secret.
- Competitor price observations entered by the user and an AI report screen.
- JSON backup/import and CSV export.

Google OAuth still requires the Google provider's Client ID and Client Secret to be configured in Supabase Auth. Real-device testing with confirmed accounts remains necessary.

## Supabase project and database

Project ref: `viiyfnexmxdacoywwedc` (eu-west-1, PostgreSQL 17).

The production database has the following public tables with RLS enabled:
- Monitoring: `tracked_products`, `product_snapshots`, `scan_jobs`, `scan_logs`, `ai_recommendations`, `user_notifications`.
- Calculator sync: `calculation_records`, including the `deleted_at` tombstone marker.
- AI/marketplace: `marketplace_connections`, `research_reports`, `competitor_observations`.

Applied migration history:
- `20261223235022_profitlens_marketplace_monitoring_core`
- `20261223235034_profitlens_monitoring_fk_indexes`
- `20261224000415_profitlens_calculation_cloud_sync`
- `20261226113725_profitlens_rls_privilege_hardening`
- `20261226113727_profitlens_sync_tombstones`
- `20261226113728_profitlens_research_and_marketplace_credentials`

The `marketplace_connections` table deliberately has no client policies or client grants. Only server-side service-role code can access encrypted marketplace credentials. Calculator and research data use user-scoped RLS policies. The public SECURITY DEFINER warning for `rls_auto_enable()` was resolved by revoking API-role execution.

## Deployed Edge Functions

All three functions are active with JWT verification enabled:
- `profitlens-products`: authenticated list/create/delete operations for tracked product URLs. It uses the caller JWT and RLS.
- `profitlens-ai-research`: analyzes the user's product context and supplied competitor observations; stores per-user reports.
- `profitlens-trendyol`: stores encrypted seller credentials, reads approved products, and retrieves orders within a bounded date range.

Required Edge Function secrets that must be configured in the Supabase Dashboard:
- `OPENAI_API_KEY`: required for AI reports. `OPENAI_MODEL` is optional and defaults to `gpt-6-luna`.
- `TRENDYOL_CREDENTIALS_ENCRYPTION_KEY`: required to save/decrypt Trendyol credentials; must be a Base64-encoded 32-byte key.

The platform-provided Supabase service-role environment variable is used only inside Edge Functions. It must never be added to Android or web source.

## Authentication configuration still requiring dashboard work

In Supabase Auth URL Configuration:
- Site URL: `https://profitlens-web-public.vercel.app`.
- Add `https://profitlens-web-public.vercel.app/**` to Redirect URLs.
- Preserve `profitlens://auth/callback` and `profitlens://auth/reset` for Android PKCE callbacks.

In Supabase Auth Providers, configure Google OAuth Client ID and Client Secret. These values are not present in the repository and must be supplied by the project owner.

Leaked-password protection is currently disabled in Supabase Auth and should be enabled before public release.

## Actual integration boundary

AI research currently analyzes product information and competitor prices supplied by the user. It does not independently scrape marketplace pages or run a daily scheduled scan. Scheduled marketplace scanning requires permitted data sources or official API access, a scheduler/worker, rate limits, and explicit scan freshness/error states. The app does not automatically change marketplace prices.

## Build and verification

- Android CI runs Deno type checks for all three Edge Functions, Android unit tests, and a debug APK build.
- The manually triggered `Android Signed Release` workflow produces a signed APK and AAB after the four keystore GitHub Actions secrets are configured. See [release-signing.md](release-signing.md).
- Web Playwright tests cover the email verification and password-reset callback flow.
- Authentication, Google OAuth, cloud sync across two real devices, Trendyol API access, and AI provider calls still require live account/device tests after the required provider settings and secrets are added.

## Safety constraints

- Keep the calculator usable offline after a successful sign-in.
- Never bundle Supabase service-role credentials in the APK or browser code.
- Keep marketplace credentials encrypted server-side.
- Do not automatically change marketplace prices; recommendations remain user-approved.
- Use official or permitted marketplace data sources, per-marketplace adapters, rate limits, and clear scan freshness/error states.


## Web deployment

The current live URL is `https://profitlens-web-public.vercel.app`. An approval-gated GitHub Actions workflow has been added for the Vercel project in the VektörHub team. It stages a production deployment, smoke-tests it, and promotes the same deployment only after the GitHub `production` environment gate. Configure the `VERCEL_TOKEN` repository secret and a required reviewer on that environment. The workflow becomes available on the default branch after PR #3, PR #2, then PR #1 are merged. See [vercel-deploy.md](docs/vercel-deploy.md).
