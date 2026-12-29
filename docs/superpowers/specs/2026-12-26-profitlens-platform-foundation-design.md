# ProfitLens Platform Foundation — Design

## Intent
Deliver one ProfitLens product with a shared Supabase identity and entitlement model, a distinct responsive Web SaaS, and a genuine native Android application. The goal is reliable cross-platform selling analysis without leaking private workspace data or trusting client-submitted subscription state.

## Goals
- Shared user identity and server-verified subscription entitlement across web and Google Play.
- Owner-scoped profile, saved product calculations, and account deletion workflow.
- Semantic design tokens, persistent theme selection, low-cost continuous Lottie background, and clean typography/layout.
- Web-only responsive SaaS experience with login isolation, live calculator, dynamic evidence-based Product Radar, plan information, and verified Play Store destination.
- Native Kotlin + Jetpack Compose + Material Design 3 Android experience with calculator, Product Radar, subscription, account deletion, and release-ready configuration.

## Non-goals
- Replacing Supabase or Vercel.
- Turning Android into a WebView wrapper.
- Fabricating marketplace prices, seller counts, demand, reviews, or sales volume.
- Treating client-side status as proof of a paid subscription.
- Automatically cancelling Google Play subscriptions as a side effect of account deletion.
- Replacing existing calculation history or changing its validated profit formula without regression tests.

## Constraints
- Existing production data and user accounts must remain intact.
- Additive database migrations only; ownership is always checked with RLS.
- Subscription writes are server-side only; Google Play purchase tokens are verified server-side and only their hash/reference is stored.
- No service-role key, billing secret, or marketplace credential in browser/mobile code.
- Web and Android share brand identity and Supabase records but have independent UI components.
- Theme colors, typography, spacing, radii, and elevation are centralized; new UI components consume semantic tokens.
- Lottie JSON is used, not GIF; animations pause when the document/app is backgrounded and respect reduced-motion preferences.
- Android implementation is Kotlin/Compose Material 3, not Java Views or WebView.
- Commission presets are editable planning assumptions, not guaranteed current marketplace tariffs.
- VAT is modelled separately from marketplace commission and income/corporate tax.

## Approaches
1. Extend the current hybrid Java Android/web project incrementally. This minimizes immediate risk but leaves the Android UI non-native Compose and increases future maintenance cost.
2. Preserve the existing working Java Android app while introducing a Kotlin Compose application shell and migrating features in tested slices. This maintains a fallback path and allows the app to become genuinely native without an all-at-once rewrite. **Chosen.**
3. Rebuild both clients from scratch. Rejected because it risks current login, sync, saved calculations, and product research behavior.

## Architecture
- Supabase Postgres owns profiles, subscriptions, saved products, account-deletion requests, and user-scoped existing records.
- Edge Functions own privileged billing verification, subscription mutation, and Auth Admin account deletion.
- Web remains a Vite app deployed on Vercel, using semantic CSS tokens, lazy workspace mounting, Lottie Player, and the existing Supabase client.
- Android gains a Kotlin/Compose app surface using Material 3, Lottie Compose, Google Play Billing, and existing Supabase API contracts.
- GitHub work is isolated on a feature branch and delivered through a reviewable PR. No production deploy or PR merge occurs until checks pass.

## Success criteria
- RLS and privilege tests pass; user A cannot read or mutate user B data; clients cannot set their own Pro status.
- New and existing users have profile + free subscription rows.
- Logged-out web document has no mounted workspace DOM or user workspace content.
- Calculator initializes with valid outputs and tests VAT modes, return reserve modes, quantity, and break-even.
- Product Radar only renders actual matched listings and source evidence.
- Android app builds as a native Compose application and passes unit/build checks.
- Account deletion is available in-app and on the web; the server removes Auth identity and cascades owned data.
- A release AAB can be built only after the user's signing material and Google Play configuration are supplied.

## Implementation decisions
- The repository currently contains a Vite web app and a Java Android app. The native Compose app will be introduced as a separate Kotlin source/application surface first; legacy Android functionality remains available during migration.
- The existing Supabase project is the only backend; Vercel hosts the web frontend. No additional paid server is introduced.
- Account deletion is a request + privileged Edge Function flow. Deleting an Auth user cascades owned records; Google Play subscription cancellation remains a separate user-managed action.
