# ProfitLens Products Edge Function

Deployed to the dedicated ProfitLens Supabase project as `profitlens-products` (JWT verification enabled).

## Contract
- `GET /functions/v1/profitlens-products`: list up to 200 products belonging to the authenticated user.
- `POST /functions/v1/profitlens-products`: add a product URL. JSON fields: `product_url` (required HTTPS URL), `currency` (TRY/USD/EUR/GBP, default TRY), `scan_interval_hours` (1..168, default 24), optional `title`.
- `DELETE /functions/v1/profitlens-products?id=<uuid>`: delete only the authenticated user's product.

Supported domains are explicitly allow-listed: Trendyol, Hepsiburada, Amazon TR/US, n11, Pazarama, Çiçeksepeti and idefix. URL validation is not a promise that every product page can be crawled; access rules, anti-bot controls and marketplace terms still apply.

The function uses the caller's JWT with the Supabase anon key and relies on RLS. It does not use or expose the service-role key. The Android client still needs its Auth flow and API client integrated before this endpoint is used by the app.
