# ProfitLens Platform Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship a secure cross-platform ProfitLens SaaS and native Android foundation while preserving existing users, records, and calculation behavior.

**Architecture:** Supabase owns identity, user data, and server-verified entitlements. Vercel hosts a Vite SaaS client. Android is migrated to Kotlin + Jetpack Compose + Material 3 in incremental slices, with the existing Java implementation retained until feature parity.

**Tech Stack:** Supabase Postgres/Auth/Edge Functions, Vite, JavaScript, semantic CSS, Lottie Player, Kotlin, Jetpack Compose, Material 3, Lottie Compose, Google Play Billing.

**Spec:** `docs/superpowers/specs/2026-12-26-profitlens-platform-foundation-design.md`

## Global Constraints
- Never drop or rewrite existing user data.
- Every exposed user table has RLS and explicit least-privilege grants.
- Subscription state is server-written only and never inferred from user-editable metadata.
- Never expose service-role keys or billing credentials to web/mobile clients.
- Web workspace DOM is mounted only after an authenticated session is confirmed.
- Android must be native Compose; no WebView substitution.
- Theme, typography, spacing, radii, and elevation are semantic tokens.
- Lottie animation pauses when backgrounded and respects reduced-motion settings.
- Product Radar renders only verified marketplace evidence.
- Preserve current calculation formula and add regression tests before changing it.
- Do not deploy or merge production changes before full verification.

## Review Focus
- Authenticated user changes identity while stale local cache exists.
- A client attempts to promote itself to Pro or edit billing references.
- Account deletion is retried, interrupted, or called without a valid session.
- VAT included/excluded and return reserve percentage/fixed produce edge values.
- Product Radar returns zero results, partial evidence, invalid URLs, or mixed currencies.

---

### Task 1: Supabase identity and data boundaries
**Files:**
- Create: `supabase/migrations/20261226190000_profitlens_platform_identity_entitlements_and_account_deletion.sql`
- Create: `supabase/migrations/20261226190001_profitlens_profile_timestamp_server_owned.sql`
- Create: `supabase/tests/verify_profitlens_platform_security.sql`

**Interfaces:**
- Produces `profiles`, `subscriptions`, `saved_products`, `account_deletion_requests`, and `request_account_deletion()`.
- Auth trigger bootstraps profiles and free entitlements for new users.

- [x] Add additive schema and owner-scoped RLS.
- [x] Make subscription writes and marketplace credentials server-only.
- [x] Add account-deletion request RPC.
- [x] Apply migration and verify grants/RLS with live SQL checks.
- [x] Run Supabase security advisors.

### Task 2: Web theme and ambient motion
**Files:**
- Create: `web/theme.css`
- Create: `web/assets/lottie/profitlens-ambient.json`
- Modify: `web/index.html`
- Modify: `web/styles.css`
- Modify: `web/app.js`
- Test: `web/tests/theme-and-layout.spec.js`

**Interfaces:**
- `window.profitLensTheme.set(theme)` accepts `"acik"` or `"koyu"`.
- Theme persists under `profitlens-tema`.
- One ambient Lottie layer pauses when page is hidden.

- [ ] Add semantic light/dark tokens and compatibility aliases.
- [ ] Replace fixed theme bootstrap with persistent light/dark selection.
- [ ] Add a single local Lottie background and lifecycle/reduced-motion handling.
- [ ] Add flex/grid gap rules for all brand labels and headings.
- [ ] Verify CSS build and browser tests.

### Task 3: Web authentication, calculator, and Product Radar
**Files:**
- Modify: `web/index.html`
- Modify: `web/app.js`
- Modify: `web/styles.css`
- Create: `web/calculator.js`
- Create: `web/tests/calculator.spec.js`
- Create: `supabase/functions/profitlens-account-delete/index.ts`
- Create: `supabase/functions/profitlens-billing-webhook/index.ts` only if current payment provider is confirmed and configured.

**Interfaces:**
- Workspace content mounts only after `supabase.auth.getSession()` returns an authenticated user.
- Calculator exports `calculateProfit(input)` and returns item totals, per-unit totals, margin, break-even, and target price.
- Product Radar continues using the existing `profitlens-product-radar` Edge Function and verified source list.
- Account deletion endpoint requires a valid JWT and uses server-side Auth Admin delete.

- [ ] Lazy-mount workspace DOM and isolate per-user state.
- [ ] Add plan/entitlement view and a Play Store CTA that only links to a verified listing URL.
- [ ] Add tested calculator modes: percentage/fixed reserve, VAT included/excluded, quantity, break-even, editable marketplace presets.
- [ ] Preserve strict Product Radar evidence filtering and dynamic result counts.
- [ ] Add idempotent account-deletion Edge Function and web control.
- [ ] Run web build and Playwright suite.

### Task 4: Native Android Compose foundation
**Files:**
- Modify: `settings.gradle`
- Modify: `app/build.gradle` or create Kotlin DSL module build file after checking plugin versions.
- Create: `app/src/main/java/com/profitlens/app/ui/theme/Color.kt`
- Create: `app/src/main/java/com/profitlens/app/ui/theme/Type.kt`
- Create: `app/src/main/java/com/profitlens/app/ui/theme/Theme.kt`
- Create: `app/src/main/java/com/profitlens/app/ui/motion/AmbientLottie.kt`
- Create: `app/src/main/java/com/profitlens/app/ProfitLensComposeActivity.kt`

- [ ] Add Compose compiler/plugin and pinned dependency versions.
- [ ] Add Material 3 light/dark token sets.
- [ ] Add lifecycle-aware Lottie Compose component.
- [ ] Create Compose application entry point while retaining legacy Java activities as a temporary fallback.
- [ ] Run Android unit tests and assembleDebug.

### Task 5: Native screens and release readiness
**Files:**
- Create: Compose dashboard, calculator, Product Radar, subscription, and account screens.
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: app Gradle configuration and ProGuard rules.
- Create: account deletion and billing client/repository classes.

- [ ] Add bottom navigation and native screen transitions.
- [ ] Port calculation behavior with parity tests.
- [ ] Add Product Radar source links and evidence presentation.
- [ ] Add Google Play Billing purchase/restore and server verification flow.
- [ ] Add account deletion confirmation and server call.
- [ ] Configure R8/ProGuard, target SDK, privacy links, and AAB output.
- [ ] Build unsigned/debug bundle and verify release build configuration; signed AAB requires user keystore material.

## Delivery gates
- Code Review checklist and full branch review.
- Daybreak security scan where the connected scan workflow can access the repository.
- Supabase security advisor + SQL RLS/privilege checks.
- Web build + Playwright.
- Android unit tests + debug/release bundle build.
- No production deployment or merge until the above gates are green.
