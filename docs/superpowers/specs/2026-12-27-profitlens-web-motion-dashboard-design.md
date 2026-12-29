# ProfitLens Web Motion & Dashboard Upgrade — Design

## Intent
Upgrade the existing ProfitLens web companion UI with restrained, continuous vector motion, clearer calculator inputs, account-level subscription presentation, and safe saved-calculation deletion. Preserve the current visual language, authentication, cross-device sync contract, and live Supabase data.

## Goals
- Use Lottie JSON only for motion assets; no GIFs.
- Add ambient login/hero motion, radar idle/loading states, an empty-record illustration, and a one-shot save confirmation.
- Add smooth calculator result/bar transitions and dashboard hover/cloud pulse micro-interactions.
- Show subscription status from the signed-in user's own `subscriptions` row; show a Pro badge or a route to Plans.
- Add marketplace commission quick presets, explicit return reserve mode, quantity total contribution, total cost/expense wording, and break-even wording.
- Add confirmed saved-calculation deletion using the existing `calculation_records.deleted_at` tombstone contract.
- Fix duplicate HTML IDs and make the Google Play link appear only when the official listing URL is configured and validated.

## Non-goals
- No production database schema changes or subscription mutations.
- No account deletion workflow changes.
- No changes to the Android app UI or calculation engine.
- No production deployment, domain changes, or merge to `main`.

## Constraints and verified baseline
- Source of the web app is `web/` inside `vektoryazilim001/ProfitLens-Android`; no separate `profitlens-web` GitHub repository is available.
- Work branches from `feat/profitlens-platform-foundation`, which currently backs draft PR #13.
- Canonical Vercel project is `profitlens-web-public`, Vite, but it currently has no Git-linked project entry in the connected Vercel account. Do not assume automatic preview deployment.
- Supabase project `viiyfnexmxdacoywwedc` has `subscriptions` with RLS and a SELECT-own policy. Read only the current user's row in the client.
- Supabase `calculation_records.deleted_at` tombstone migration `20261226113727_profitlens_sync_tombstones` is applied. RLS has user-owned SELECT/INSERT/UPDATE policies. Android sync merger already honors remote tombstones.
- Existing calculator supports reserve mode, quantity, break-even, and marketplace presets; work should expose and clarify those behaviors rather than duplicate formulas.
- Respect reduced-motion preferences and document visibility; ambient and radar motion must be decorative and non-interactive.

## Approaches
1. **Modify the existing vanilla Vite app in place (chosen).** Reuse `workspace.html`, `app.js`, `styles.css`, `theme.js`, `calculator.js`, and existing tests. This preserves the deployed app's architecture and Supabase contract.
2. Rebuild the web UI in a new framework. Rejected because it expands risk and duplicates a working app.
3. Build a separate standalone web repository. Rejected because the source is already versioned under the Android monorepo and the Vercel project is not Git-linked.

## Design decisions
- Lottie files live under `web/assets/lottie/`; use `<lottie-player background="transparent" loop autoplay>`. The save confirmation uses `loop=false`.
- The signed-in workspace owns the theme toggle in the top bar. Persist the existing `profitlens-tema` key and synchronize through the existing theme module.
- Subscription presentation uses a user-scoped query: `subscriptions.select(status).eq(user_id, session.user.id).maybeSingle()`. If the read fails, do not guess Free or Pro.
- Deletion is a soft delete: write `deleted_at` and `updated_at`, preserve the row and payload, remove it from the active local list, and merge remote tombstones before local records. Do not issue physical DELETE.
- Google Play CTA remains hidden until a valid official `play.google.com/store/apps/details?id=com.profitlens.app` URL is configured.

## Acceptance criteria
- All six requested groups are implemented in the web UI.
- No duplicate element IDs remain in the entry page/workspace.
- Calculator outputs remain mathematically consistent; presets populate only commission assumptions.
- A remote tombstone hides stale local data; a newer local edit can intentionally recreate a record, matching Android's merge semantics.
- Unit tests and production build pass; Playwright is run if the configured browser runtime is available.
- Changes are committed to a dedicated branch and opened as a PR into the existing feature branch, not merged or deployed.
