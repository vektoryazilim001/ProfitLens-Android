import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), { status, headers: cors });
}

function boundedText(value: unknown, max: number): string {
  return typeof value === "string" ? value.trim().slice(0, max) : "";
}

const recentRequests = new Map<string, number[]>();

function optionalMoney(value: unknown): number | null {
  if (value === null || value === undefined || value === "") return null;
  const n = Number(value);
  return Number.isFinite(n) && n >= 0 && n <= 100_000_000 ? n : null;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json(405, { error: "method_not_allowed" });

  const authorization = req.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) return json(401, { error: "missing_bearer_token" });

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const openAiKey = Deno.env.get("OPENAI_API_KEY");
  if (!supabaseUrl || !anonKey) return json(503, { error: "server_configuration_missing" });
  if (!openAiKey) return json(503, { error: "ai_provider_not_configured" });

  const auth = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: userData, error: authError } = await auth.auth.getUser();
  if (authError || !userData.user) return json(401, { error: "invalid_session" });

  let body: Record<string, unknown>;
  try {
    const raw = await req.text();
    if (raw.length > 8000) return json(413, { error: "payload_too_large" });
    body = JSON.parse(raw);
  } catch {
    return json(400, { error: "invalid_json" });
  }

  const query = boundedText(body.query, 180);
  const marketplace = boundedText(body.marketplace, 40).toLowerCase() || "trendyol";
  const category = boundedText(body.category, 100);
  const currency = boundedText(body.currency, 3).toUpperCase() || "TRY";
  const budget = optionalMoney(body.budget);
  const unitCost = optionalMoney(body.unit_cost);
  const targetMargin = optionalMoney(body.target_margin);

  if (query.length < 2) return json(400, { error: "search_query_too_short" });
  if (!["trendyol", "hepsiburada", "amazon_tr", "n11", "pazarama", "general"].includes(marketplace)) {
    return json(400, { error: "unsupported_marketplace" });
  }
  if (!["TRY", "USD", "EUR", "GBP"].includes(currency)) return json(400, { error: "unsupported_currency" });
  if (body.budget !== undefined && budget === null) return json(400, { error: "invalid_budget" });
  if (body.unit_cost !== undefined && unitCost === null) return json(400, { error: "invalid_unit_cost" });
  if (body.target_margin !== undefined && (targetMargin === null || targetMargin >= 90)) {
    return json(400, { error: "invalid_target_margin" });
  }

  const now = Date.now();
  const recent = (recentRequests.get(userData.user.id) ?? []).filter((time) => now - time < 10 * 60 * 1000);
  if (recent.length >= 3) return json(429, { error: "research_rate_limit_reached", retry_after_seconds: Math.ceil((10 * 60 * 1000 - (now - recent[0])) / 1000) });
  recent.push(now);
  recentRequests.set(userData.user.id, recent);

  const marketplaceNames: Record<string, string> = {
    trendyol: "Trendyol Türkiye",
    hepsiburada: "Hepsiburada Türkiye",
    amazon_tr: "Amazon Türkiye",
    n11: "n11 Türkiye",
    pazarama: "Pazarama Türkiye",
    general: "Türkiye e-ticaret pazarı genelinde",
  };

  const model = Deno.env.get("OPENAI_RESEARCH_MODEL") || Deno.env.get("OPENAI_MODEL") || "gpt-6.3-astra";
  const prompt = [
    "You are ProfitLens Product Radar, a conservative e-commerce market research analyst.",
    "Research the user's product idea using current public web sources. Search the web; do not answer from memory alone.",
    "Return a Turkish-language report with these exact sections: Yönetici özeti; Ürün ve pazar sinyalleri; Rakip/fiyat görünümü; Birim ekonomi; Riskler; Test planı; Kaynaklar.",
    "Only state product prices, review counts, seller counts, rankings, availability, demand indicators or trends when supported by retrieved sources. For every factual market claim, attach the source URL in a markdown link.",
    "Never invent sales volume, revenue, market share, competitor count, search volume, or a product price. Distinguish observed facts from directional interpretation. If reliable public evidence is insufficient, say so explicitly.",
    "Do not claim access to private marketplace seller data. Public listing prices are asking prices, not completed sales. Reviews and rankings are indirect demand signals, not exact sales.",
    "If a precise product listing cannot be verified, provide a niche-level research result and clearly label it as such. Do not fabricate product URLs.",
    "For unit economics, use only the user's supplied costs and target margin. If cost inputs are missing, provide a fill-in formula rather than an invented profit. State that taxes, commissions, shipping and advertising vary by seller and must be confirmed.",
    "End with a clear confidence level (high/medium/low) and list the missing evidence that would improve the decision.",
    "",
    "Research request:",
    "Product idea / keyword: " + query,
    "Category: " + (category || "Not specified"),
    "Target marketplace: " + marketplaceNames[marketplace],
    "Currency: " + currency,
    "Budget: " + (budget === null ? "Not supplied" : budget + " " + currency),
    "Unit sourcing cost: " + (unitCost === null ? "Not supplied" : unitCost + " " + currency),
    "Target net margin: " + (targetMargin === null ? "Not supplied" : targetMargin + "%"),
  ].join("\n");

  try {
    const response = await fetch("https://api.openai.com/v1/responses", {
      method: "POST",
      headers: { Authorization: "Bearer " + openAiKey, "Content-Type": "application/json" },
      body: JSON.stringify({
        model,
        tools: [{ type: "web_search", search_context_size: "medium" }],
        tool_choice: "required",
        max_tool_calls: 5,
        input: prompt,
        max_output_tokens: 2800,
      }),
      signal: AbortSignal.timeout(90000),
    });
    if (!response.ok) {
      const detail = await response.text();
      return json(502, { error: "research_provider_failed", status: response.status,
        detail: detail.slice(0, 600) });
    }
    const provider = await response.json();
    const output = Array.isArray(provider.output) ? provider.output as Array<Record<string, unknown>> : [];
    const textParts: string[] = [];
    const sources = new Map<string, { url: string; title: string }>();
    for (const item of output) {
      if (item.type !== "message" || !Array.isArray(item.content)) continue;
      for (const part of item.content as Array<Record<string, unknown>>) {
        if (part.type !== "output_text" || typeof part.text !== "string") continue;
        textParts.push(part.text);
        const annotations = Array.isArray(part.annotations) ? part.annotations as Array<Record<string, unknown>> : [];
        for (const annotation of annotations) {
          if (annotation.type !== "url_citation" || typeof annotation.url !== "string") continue;
          const url = annotation.url;
          if (!url.startsWith("https://")) continue;
          sources.set(url, { url, title: typeof annotation.title === "string" ? annotation.title.slice(0, 240) : url });
        }
      }
    }
    const report = textParts.join("\n").trim();
    if (!report) return json(502, { error: "empty_research_report" });
    return json(200, {
      report,
      sources: [...sources.values()].slice(0, 20),
      metadata: {
        marketplace,
        currency,
        generated_at: new Date().toISOString(),
        evidence_mode: "public_web_research",
      },
    });
  } catch {
    return json(502, { error: "research_provider_unavailable" });
  }
});
