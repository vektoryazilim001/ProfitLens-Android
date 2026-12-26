# ProfitLens Web Dashboard

A static Vercel-hosted companion interface for the ProfitLens Android application.

## Deployment
- Vercel root directory: \`web\`
- Framework preset: Other / static
- Build command: none
- Output directory: \`.\`
- Entry point: \`index.html\`

## Backend
Uses the dedicated ProfitLens Supabase project with the public publishable key and the signed-in user's access token. No service-role key or server secret is shipped to the browser. All calculator row access relies on the existing \`calculation_records\` RLS policies.

## Cross-device data contract
The web app reads and upserts \`calculation_records(user_id, record_id, payload, updated_at)\`, matching the Android client payload shape:
\`id, name, currency, date, cost, price, fee, shipping, advertising, tax, extra, reserve, target\`.

The web preview deliberately does not issue physical DELETE requests. The Android cross-device tombstone migration has not yet been applied to the live database; physical deletes here could cause stale Android copies to reappear. Deletion UI will be enabled after the tombstone migration is safely applied and verified.

## Current preview scope
Email/password auth, calculator, saved calculations, KPI overview, CSV export, cloud sync, and the Product Radar research workspace. Product Radar calls the authenticated `profitlens-product-radar` Edge Function; the OpenAI key remains server-side. Trendyol seller account operations remain Android-side.
