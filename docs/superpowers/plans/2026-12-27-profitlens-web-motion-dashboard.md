# ProfitLens Web Motion & Dashboard Upgrade Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Deliver the six requested UI, animation, calculator, subscription, and safe deletion upgrades in the existing ProfitLens Vite web app.

**Architecture:** Extend the vanilla Vite workspace and its existing Supabase client. Extract the cross-device record merge into a small pure module so tombstone behavior can be tested independently. Keep subscription reads user-scoped and keep all writes within the existing RLS-protected calculation_records table.

**Tech Stack:** Vite, vanilla JavaScript, CSS custom properties, Lottie Player + Lottie JSON, Supabase JS 2.57.4, Node test runner, Playwright.

**Spec:** `docs/superpowers/specs/2026-12-27-profitlens-web-motion-dashboard-design.md`

## Global Constraints
- No GIF assets; Lottie JSON only.
- Use existing semantic theme tokens and `profitlens-tema` localStorage key.
- Do not alter production schema, subscription rows, auth settings, or Android code.
- Do not physically delete calculation records; use `deleted_at` tombstones.
- Do not merge into `main` or deploy to production.
- Respect reduced motion and hidden-tab behavior.

## Review Focus
- Remote tombstones must suppress stale local records, including records cached before a device was offline.
- A later, newer edit must be able to recreate a tombstoned record, matching Android SyncMerger.
- Subscription query failures must not be represented as Free or Pro.
- Duplicate IDs must not break theme toggling or app workspace mounting.
- Calculator percent/fixed return reserve and quantity totals must remain backward compatible.

---

### Task 1: Record synchronization and tombstone correctness

**Files:**
- Create: `web/record-sync.js`
- Modify: `web/app.js`
- Test: `web/tests/record-sync.test.js`
- Modify: `web/package.json` only if test script needs expansion

**Interfaces:**
- Produces `mergeCalculationRecords(localRecords, remoteRows)` returning active records sorted newest-first.
- Remote rows include `record_id`, `payload`, and nullable `deleted_at`.

- [x] Write tests for tombstone suppression, newer local resurrection, and newer remote payload precedence.
- [x] Run `npm run test:unit` and confirm the new tests fail because the helper is missing.
- [x] Implement the pure merge helper.
- [x] Update `loadRecords` to select `deleted_at` and use the helper; include `deleted_at: null` in active upserts.
- [x] Re-run unit tests and confirm all pass.

### Task 2: Calculator clarity and responsive controls

**Files:**
- Modify: `web/workspace.html`
- Modify: `web/app.js`
- Modify: `web/calculator.js` only if a calculation contract gap is found
- Test: `web/tests/calculator.test.js`

**Interfaces:**
- Reuse `getMarketplacePreset` and `calculateProfit`.
- Preset buttons set the existing marketplace select and commission field.

- [x] Add assertions for fixed/percent reserve and quantity-scaled total contribution.
- [x] Run unit tests to verify the tests are meaningful.
- [x] Add Trendyol 18%, Hepsiburada 15%, Amazon TR 12%, and n11 15% pill controls.
- [x] Clarify labels for total cost/expenses, break-even price, return reserve, and quantity total contribution.
- [x] Verify calculator tests and existing preset tests.

### Task 3: Lottie states and micro-interactions

**Files:**
- Create: `web/assets/lottie/profitlens-radar.json`
- Create: `web/assets/lottie/profitlens-check.json`
- Modify: `web/index.html`
- Modify: `web/workspace.html`
- Modify: `web/app.js`
- Modify: `web/styles.css`

- [x] Add idle/loading radar card and state changes around the Product Radar request.
- [x] Add Lottie empty state for no saved records and one-shot success animation after save.
- [x] Remove duplicate theme-toggle and app-root IDs from the entry HTML.
- [x] Add value transition, progress-bar width transition, metric-card hover, cloud pulse, and no-wrap radar badge.
- [x] Confirm no GIF references are introduced and reduced-motion CSS remains effective.

### Task 4: Subscription badge and theme control

**Files:**
- Modify: `web/workspace.html`
- Modify: `web/app.js`
- Modify: `web/theme.js`
- Modify: `web/styles.css`

- [x] Add the workspace theme control beside the user profile.
- [x] Update theme module to synchronize icon, accessible label, and localStorage across theme changes.
- [x] Make `loadSubscription` query only the signed-in user's row and update the topbar badge/upgrade action.
- [x] Verify Free, Pro, expired, missing-row, and query-error presentation logic with isolated tests or static checks.

### Task 5: Safe saved-record deletion and store CTA

**Files:**
- Modify: `web/workspace.html`
- Modify: `web/app.js`
- Modify: `web/styles.css`
- Test: `web/tests/record-sync.test.js`

- [x] Add a delete action next to Edit with confirmation.
- [x] Soft-delete by upserting `deleted_at`/ `updated_at` for the current user's record; restore local state if the write fails.
- [x] Update local storage and dashboard immediately after a successful tombstone write.
- [x] Add the official Google Play CTA in the sidebar, keeping it hidden until a validated listing URL exists.
- [x] Verify no physical DELETE operation is present in the web record flow.

### Task 6: Quality gate and handoff

**Files:**
- Review all changed files.
- No production database migration is expected.

- [x] Run `npm run test:unit`.
- [x] Run `npm run build`.
- [x] Run `npm run test:e2e` if the available runtime can launch Chromium.
- [x] Review security, accessibility, responsive behavior, and cross-device tombstone semantics.
- [x] Commit to the task branch and open a PR targeting `feat/profitlens-platform-foundation`.
- [x] Do not merge or deploy.
