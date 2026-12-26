# ProfitLens — Feature research and implementation notes

Updated: 2026-12-26

This document records the six requested product areas, the implementation approach, and the external configuration still required before production activation.

## 1. Account, authentication and cloud synchronization

Implemented in the Android client:
- Email/password sign-in and signup.
- PKCE for signup confirmation, Google OAuth and password recovery.
- Native callback routes: `profitlens://auth/callback` and `profitlens://auth/reset`.
- AES-GCM encrypted refresh/access session storage backed by Android Keystore.
- Refresh-token rotation, server-side local-scope logout, and password update after recovery.
- Lifecycle/change-triggered cloud sync, 500-row pages, 100-row upserts and delete tombstones.
- Conflict resolution by record timestamp; local records and JSON/CSV backups remain available offline.

Database dependency:
- `20261226113727_profitlens_sync_tombstones.sql` adds `deleted_at`.
- Migration order: recovery/security PR first, sync PR second, research/credentials migration third.

Important:
- Supabase Auth redirect allowlist must include both custom URLs above.
- Google provider must be enabled in Supabase Auth and configured with a Google OAuth client. The Google redirect URI is `https://viiyfnexmxdacoywwedc.supabase.co/auth/v1/callback`.
- Automatic sync runs on app resume and local changes; Android force-stop prevents guaranteed background execution.
- A real-user, two-device test is still required.

## 2. Saved calculations

Implemented:
- Search by product name.
- Sort by newest, highest net contribution, highest margin, and name.
- Edit and delete actions.
- Net contribution, net margin, gross profit and total expense summaries.
- Legacy records remain readable; absent advertising/tax fields default to zero.
- CSV export now includes advertising and tax; JSON backup/import remains supported.

## 3. Profit calculator and dashboard

Implemented:
- Product cost and sale price.
- Marketplace commission percentage.
- Shipping, advertising, tax percentage, other operating costs and returns/damage allowance.
- Net contribution, gross profit, total expenses and net contribution margin.
- Suggested sale price for a target net margin.
- Live cost/contribution composition bar.
- Premium dark palette, gradient hero panel, elevated cards and 3D-style brand mark.

Formula:
`Net contribution = sale price - product cost - commission - shipping - advertising - tax - other costs - returns allowance`.

Tax and commission are modeled as percentages of sale price. The app does not determine a seller's legal tax treatment; the user must enter the correct effective rate for their situation.

## 4. Trendyol seller API

Implemented as a read-only integration:
- Supplier ID, API Key and API Secret are entered in the app.
- Credentials are encrypted server-side with AES-256-GCM; the encryption key is an Edge Function secret.
- Order V2 endpoint retrieves the last seven days (server permits a maximum two-week query window).
- Product V2 approved-products endpoint retrieves the seller's own approved products.
- Results exclude customer names, addresses and contact details.
- No product price/stock updates, order status changes, invoices or customer messages are sent.

Official API references:
- Authorization: https://developers.trendyol.com/docs/2-authorization
- Order V2 packages: https://developers.trendyol.com/docs/sipari%C5%9F-paketlerini-%C3%A7ekme-getshipmentpackages
- Product V2 approved products: https://developers.trendyol.com/docs/%C3%BCr%C3%BCn-filtreleme-onayl%C4%B1-%C3%BCr%C3%BCn-v2

Trendyol seller API only exposes the authenticated seller's own store data. It does not provide competitors' private seller prices. No scraping or seller-account password login is used.

## 5. AI marketplace product research

### Product Radar v1 (new)
- Native Android and web research screens submit a product idea/category and optional budget, unit cost and target margin.
- The authenticated `profitlens-product-radar` Edge Function invokes the OpenAI Responses API hosted `web_search` tool and returns a Turkish report with extracted source URLs.
- Search scope can target Trendyol, Hepsiburada, Amazon Türkiye, n11, Pazarama or the general Turkish market.
- Evidence policy: public listing prices are asking prices, not completed sales; ratings/reviews/rankings are indirect demand signals; private seller data is not accessed; sales volumes, revenue and seller counts must not be invented.
- This v1 does not yet persist general keyword research reports or run scheduled background scans. The in-memory burst guard is best-effort only and is not a durable quota; persistent rate limits are required before broad paid rollout.
- Requires `OPENAI_API_KEY`; optional `OPENAI_RESEARCH_MODEL` overrides the default research model. Deploy the Edge Function with JWT verification enabled.


Implemented foundation:
- User can add HTTPS product URLs from Trendyol, Hepsiburada, Amazon TR/US, n11, Pazarama, Çiçeksepeti and idefix.
- User can enter competitor observations (marketplace, price and optional product URL).
- Observations are saved as user-scoped price history in `competitor_observations` and can be viewed from each tracked product.
- Server verifies ownership of the tracked product and calls the OpenAI Responses API.
- AI report includes summary, market position, suggested price, net profit/margin, opportunities, risks, evidence quality and next actions.
- Reports are stored per user in `research_reports`; AI calls are limited to 20 per user per hour.
- Prompt explicitly prohibits invented competitor prices, sales volumes or live market claims.

Not implemented / data limitation:
- The official seller API cannot search competitors' private seller listings.
- Public marketplace product-search feeds or licensed data-provider APIs are not yet connected. Until an authorized source is connected, competitor prices are user-entered observations and are labelled as such.
- Scheduled price crawling, historical price snapshots, market-wide demand estimation and AI alerts require an authorized data source and a scheduled worker. The current product watchlist stores product URLs; it does not scrape them.

## 6. Premium UI and design system

Implemented:
- Deep navy surfaces, lavender accent, high-contrast typography.
- Gradient brand mark and elevated hero/cards.
- Separate research and Trendyol integration screens.
- Dark Android system bars and matching app theme.
- Existing calculator and backup workflows preserved.

## Competitor research references

- Trendyol Seller Center: sales performance, best-selling products, order views, stock status and price/stock management. https://play.google.com/store/apps/details?id=com.trendyol.sellercenter
- Profit Calc: true profit dashboards with COGS, fees, shipping, taxes, ad spend, ROAS, AOV, refunds and P&L. https://apps.shopify.com/profit-calc
- GoProfit: live profit, expense/ad spend tracking, P&L, alerts and scheduled reports. https://apps.shopify.com/go-profit
- Jungle Scout / Keepa comparison: product discovery filters, product tracking, historical prices, rank history and alerts. https://www.junglescout.com/resources/articles/jungle-scout-vs-keepa/
- Android Material 3 tonal elevation guidance: https://developer.android.com/develop/ui/compose/designsystems/material3
- Supabase native mobile deep links: https://supabase.com/docs/guides/auth/native-mobile-deep-linking
- OpenAI Responses API: https://platform.openai.com/docs/api-reference/responses

## Required server configuration before activation

Set these values in the ProfitLens Supabase project's Edge Function secrets (never in Android source or Git):
- `OPENAI_API_KEY`: a project-scoped OpenAI API key.
- `OPENAI_MODEL`: optional; default is `gpt-6-luna`.
- `TRENDYOL_CREDENTIALS_ENCRYPTION_KEY`: a random 32-byte key encoded as Base64.

Example PowerShell command to generate a 32-byte Base64 encryption key locally:
`$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
[Convert]::ToBase64String($bytes)
$rng.Dispose()`

Do not commit the generated key. Keep a secure offline recovery copy. Rotating it requires re-encrypting existing stored credentials before deleting the old key.

## Release gates

1. Apply and validate migrations in a non-production Supabase database first.
2. Configure Auth redirect URLs and Google provider credentials.
3. Configure Edge Function secrets.
4. Deploy `profitlens-ai-research` and `profitlens-trendyol` with JWT verification enabled.
5. Run authenticated tests for account signup, OAuth, reset, sync, tombstones, per-user RLS, Trendyol orders/products and AI report ownership.
6. Install the debug APK on a real Android device and verify offline calculations, import/export and a two-device sync before a production release.
