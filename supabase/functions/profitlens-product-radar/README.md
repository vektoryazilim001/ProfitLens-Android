# ProfitLens Product Radar

Authenticated Edge Function that runs grounded public-web research for a product idea or category.

## Request
POST `/functions/v1/profitlens-product-radar` with a Supabase access token.

```json
{
  "query": "kablosuz dikey süpürge",
  "category": "Ev ve yaşam",
  "marketplace": "trendyol",
  "currency": "TRY",
  "budget": 25000,
  "unit_cost": 1200,
  "target_margin": 20
}
```

Supported marketplaces: `trendyol`, `hepsiburada`, `amazon_tr`, `n11`, `pazarama`, `general`.

## Response
Returns a Turkish research report, a list of source URLs extracted from Responses API citations, and metadata. The function uses OpenAI Responses API hosted `web_search`; it does not scrape marketplace pages or access private seller/order data.

## Required Edge Function secrets
- `OPENAI_API_KEY`
- Optional `OPENAI_RESEARCH_MODEL` (defaults to `OPENAI_MODEL`, then `gpt-6.3-astra`)

Deploy with JWT verification enabled. Do not put OpenAI credentials in Android or browser code.

## Evidence policy
Public listing prices are asking prices, not completed sales. Reviews, rankings and availability are indirect signals. Sales volume, seller counts, revenue and demand are never invented; missing evidence must be stated. Unit economics are only calculated from user-supplied cost assumptions.
