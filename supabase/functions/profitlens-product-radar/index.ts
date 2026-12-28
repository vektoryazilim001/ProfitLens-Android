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

function normalizeResearchTerm(value: string): string {
  // Preserve the user's product spelling. Only normalize whitespace and Unicode;
  // never silently rewrite a brand or model name.
  return value.normalize("NFC").trim().replace(/\s+/g, " ");
}
function foldSearchText(value: string): string {
  return value.toLocaleLowerCase("tr-TR").replace(/ı/g, "i")
    .normalize("NFD").replace(/\p{Diacritic}/gu, "");
}
const ignoredIdentityTokens = new Set([
  "fiyat","urun","ürün","satin","al","yorum","inceleme","turkiye","turkiye",
  "trend","talep","adet","stok","kategori","new","yeni","orijinal"
]);
function identityTokens(query: string): string[] {
  return [...new Set(foldSearchText(query).split(/[^a-z0-9]+/)
    .filter((token) => token.length >= 2 && !ignoredIdentityTokens.has(token)))];
}
function editDistanceAtMostOne(a: string, b: string): boolean {
  if (a === b) return true;
  if (Math.abs(a.length - b.length) > 1 || Math.min(a.length, b.length) < 4) return false;
  let i = 0, j = 0, edits = 0;
  while (i < a.length && j < b.length) {
    if (a[i] === b[j]) { i++; j++; continue; }
    if (++edits > 1) return false;
    if (a.length > b.length) i++;
    else if (b.length > a.length) j++;
    else { i++; j++; }
  }
  if (i < a.length || j < b.length) edits++;
  return edits <= 1;
}
function identityMatch(text: string, query: string): boolean {
  const wanted = identityTokens(query);
  const found = new Set(foldSearchText(text).split(/[^a-z0-9]+/).filter(Boolean));
  if (!wanted.length) return false;
  const matched = wanted.filter((token) => [...found].some((candidate) =>
    token.length >= 4 ? editDistanceAtMostOne(token, candidate) : token === candidate
  ));
  // For named products, require the brand/model identity rather than a single
  // generic substring. One-character spelling slips are tolerated only on words.
  return matched.length === wanted.length;
}
function isRelevantResult(item: SearchResult, query: string): boolean {
  return identityMatch(item.title + " " + item.snippet, query);
}

function boundedText(value: unknown, max: number): string {
  return typeof value === "string" ? value.trim().slice(0, max) : "";
}

function optionalMoney(value: unknown): number | null {
  if (value === null || value === undefined || value === "") return null;
  const n = Number(value);
  return Number.isFinite(n) && n >= 0 && n <= 100_000_000 ? n : null;
}

// Best-effort burst protection. Edge isolates are ephemeral, so this is not a
// durable quota; persistent quotas should be added before large-scale launch.
const recentRequests = new Map<string, number[]>();

function decodeHtml(value: string): string {
  return value
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/&amp;/gi, "&").replace(/&quot;/gi, '"')
    .replace(/&#39;|&apos;/gi, "'").replace(/&lt;/gi, "<")
    .replace(/&gt;/gi, ">").replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(Number(n)))
    .replace(/&#x([\da-f]+);/gi, (_, n) => String.fromCodePoint(parseInt(n, 16)));
}

function cleanText(value: string): string {
  return decodeHtml(value.replace(/<[^>]*>/g, " "))
    .replace(/\s+/g, " ").trim().slice(0, 500);
}

function xmlTag(block: string, tag: string): string {
  const match = block.match(new RegExp("<" + tag + "(?:\\s[^>]*)?>([\\s\\S]*?)</" + tag + ">", "i"));
  return match ? cleanText(match[1]) : "";
}

type SearchResult = { title: string; url: string; snippet: string; engine: string };

function parseRss(xml: string, engine: string): SearchResult[] {
  const items = [...xml.matchAll(/<item(?:\s[^>]*)?>([\s\S]*?)<\/item>/gi)].slice(0, 8);
  return items.map((item) => {
    const block = item[1];
    return {
      title: xmlTag(block, "title"),
      url: xmlTag(block, "link"),
      snippet: xmlTag(block, "description"),
      engine,
    };
  }).filter((item) => item.title && item.url.startsWith("https://"));
}

function parseDuckDuckGo(html: string): SearchResult[] {
  const results: SearchResult[] = [];
  const blocks = [...html.matchAll(/<div[^>]+class="[^"]*result[^"]*"[^>]*>([\s\S]*?)(?=<div[^>]+class="[^"]*result[^"]*"|$)/gi)].slice(0, 8);
  for (const match of blocks) {
    const block = match[1];
    const anchor = block.match(/<a[^>]+class="[^"]*result__a[^"]*"[^>]+href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/i);
    if (!anchor) continue;
    let url = decodeHtml(anchor[1]);
    try {
      const parsed = new URL(url.startsWith("//") ? "https:" + url : url);
      const redirected = parsed.searchParams.get("uddg");
      if (redirected) url = redirected;
    } catch { continue; }
    if (!url.startsWith("https://")) continue;
    const snippet = block.match(/<a[^>]+class="[^"]*result__snippet[^"]*"[^>]*>([\s\S]*?)<\/a>/i)
      || block.match(/<div[^>]+class="[^"]*result__snippet[^"]*"[^>]*>([\s\S]*?)<\/div>/i);
    results.push({ title: cleanText(anchor[2]), url, snippet: snippet ? cleanText(snippet[1]) : "", engine: "DuckDuckGo" });
  }
  return results;
}

async function fetchText(url: string): Promise<string> {
  const response = await fetch(url, {
    headers: {
      "User-Agent": "Mozilla/5.0 (compatible; ProfitLensResearch/1.0; +https://profitlens-web-public.vercel.app)",
      "Accept": "text/html,application/rss+xml,application/xml;q=0.9,*/*;q=0.8",
    },
    signal: AbortSignal.timeout(9000),
  });
  if (!response.ok) throw new Error("HTTP " + response.status);
  return (await response.text()).slice(0, 1_500_000);
}

type MarketplaceCoverage = { key: string; label: string; resultCount: number };

async function fetchJson(url: string): Promise<unknown> {
  const response = await fetch(url, {
    headers: { "User-Agent": "Mozilla/5.0 (compatible; ProfitLensResearch/1.0)", "Accept": "application/json" },
    signal: AbortSignal.timeout(7000),
  });
  if (!response.ok) throw new Error("HTTP " + response.status);
  return await response.json();
}

async function keywordSuggestions(query: string): Promise<string[]> {
  const encoded = encodeURIComponent(query);
  const endpoints = [
    "https://suggestqueries.google.com/complete/search?client=firefox&hl=tr&q=" + encoded,
    "https://api.bing.com/osjson.aspx?query=" + encoded,
  ];
  const settled = await Promise.allSettled(endpoints.map((url) => fetchJson(url)));
  const ideas = new Map<string, string>();
  for (const result of settled) {
    if (result.status !== "fulfilled" || !Array.isArray(result.value)) continue;
    const values = result.value[1];
    if (!Array.isArray(values)) continue;
    for (const value of values) {
      if (typeof value !== "string") continue;
      const clean = value.trim().replace(/\s+/g, " ").slice(0, 120);
      const key = foldSearchText(clean);
      if (clean.length >= 3 && key !== foldSearchText(query) && identityMatch(clean, query)) ideas.set(key, clean);
    }
  }
  return [...ideas.values()].slice(0, 5);
}

const marketplaceDefinitions = [
  { key: "trendyol", label: "Trendyol", domain: "trendyol.com" },
  { key: "hepsiburada", label: "Hepsiburada", domain: "hepsiburada.com" },
  { key: "amazon_tr", label: "Amazon Türkiye", domain: "amazon.com.tr" },
  { key: "n11", label: "n11", domain: "n11.com" },
  { key: "pazarama", label: "Pazarama", domain: "pazarama.com" },
];
type ProductListing = {
  marketplace: string; title: string; url: string; snippet: string;
  price: number | null; currency: string | null; availability: string | null;
  rating: number | null; reviewCount: number | null; pageVerified: boolean;
};
function marketplaceForUrl(url: URL): typeof marketplaceDefinitions[number] | null {
  return marketplaceDefinitions.find((item) => url.hostname === item.domain || url.hostname.endsWith("." + item.domain)) ?? null;
}
function isProductDetailUrl(url: URL, marketKey: string): boolean {
  const path = url.pathname.toLowerCase();
  if (marketKey === "amazon_tr") return /\/(?:dp|gp\/product)\/[a-z0-9]{8,}/i.test(path);
  if (marketKey === "trendyol") return /-p-\d+/i.test(path);
  if (marketKey === "hepsiburada") return /(?:-p-|\/urun\/|\/product\/)/i.test(path);
  if (marketKey === "n11") return /\/urun\//i.test(path) || /-p-\d+/i.test(path);
  if (marketKey === "pazarama") return /\/urun\//i.test(path) || /\/product\//i.test(path) || /-p-\d+/i.test(path);
  return false;
}
function productNodes(value: unknown, output: Record<string, unknown>[] = []): Record<string, unknown>[] {
  if (Array.isArray(value)) { for (const item of value) productNodes(item, output); return output; }
  if (!value || typeof value !== "object") return output;
  const object = value as Record<string, unknown>;
  const types = Array.isArray(object["@type"]) ? object["@type"] : [object["@type"]];
  if (types.some((type) => typeof type === "string" && type.toLowerCase() === "product")) output.push(object);
  for (const [key, child] of Object.entries(object)) if (key === "@graph" || Array.isArray(child)) productNodes(child, output);
  return output;
}
function firstOffer(product: Record<string, unknown>): Record<string, unknown> | null {
  const offers = product.offers;
  if (Array.isArray(offers)) return (offers.find((item) => item && typeof item === "object") as Record<string, unknown>) ?? null;
  return offers && typeof offers === "object" ? offers as Record<string, unknown> : null;
}
function numericValue(value: unknown): number | null {
  const number = Number(value);
  return Number.isFinite(number) && number > 0 && number <= 100_000_000 ? number : null;
}
function extractStructuredProduct(html: string, query: string): Omit<ProductListing, "marketplace" | "url" | "snippet"> | null {
  const scripts = [...html.matchAll(/<script[^>]+type=["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/gi)];
  for (const script of scripts) {
    try {
      const data = JSON.parse(script[1].replace(/^\s*<!--|-->\s*$/g, ""));
      for (const product of productNodes(data)) {
        const title = boundedText(product.name, 240);
        if (!title || !identityMatch(title + " " + boundedText(product.model, 120) + " " + boundedText(product.sku, 120), query)) continue;
        const offer = firstOffer(product);
        const aggregate = product.aggregateRating && typeof product.aggregateRating === "object"
          ? product.aggregateRating as Record<string, unknown> : {};
        const price = numericValue(offer?.price ?? offer?.lowPrice);
        const currency = boundedText(offer?.priceCurrency, 3).toUpperCase() || null;
        const rawAvailability = boundedText(offer?.availability, 120);
        return {
          title,
          price,
          currency,
          availability: rawAvailability.includes("InStock") ? "Stokta" :
            rawAvailability.includes("OutOfStock") ? "Stokta yok" : null,
          rating: numericValue(aggregate.ratingValue),
          reviewCount: numericValue(aggregate.reviewCount ?? aggregate.ratingCount),
          pageVerified: true,
        };
      }
    } catch { /* Ignore malformed or non-product structured data. */ }
  }
  return null;
}
async function fetchProductEvidence(candidate: SearchResult, market: typeof marketplaceDefinitions[number], query: string): Promise<ProductListing | null> {
  let url: URL;
  try { url = new URL(candidate.url); } catch { return null; }
  if (!marketplaceForUrl(url) || !isProductDetailUrl(url, market.key) || !isRelevantResult(candidate, query)) return null;
  let structured: ReturnType<typeof extractStructuredProduct> = null;
  try {
    const html = await fetchText(url.href);
    structured = extractStructuredProduct(html, query);
  } catch { /* A marketplace may block server-side page access. Keep the source listing, not invented details. */ }
  return {
    marketplace: market.label,
    title: structured?.title || candidate.title,
    url: url.href,
    snippet: candidate.snippet,
    price: structured?.price ?? null,
    currency: structured?.currency ?? null,
    availability: structured?.availability ?? null,
    rating: structured?.rating ?? null,
    reviewCount: structured?.reviewCount ?? null,
    pageVerified: Boolean(structured),
  };
}
async function freeWebResearch(query: string, category: string): Promise<{
  results: ProductListing[];
  keywordIdeas: string[];
  marketplaceCoverage: MarketplaceCoverage[];
}> {
  const searchJobs = marketplaceDefinitions.map(async (market) => {
    const q = encodeURIComponent("site:" + market.domain + ' "' + query + '" ' + category);
    const engineResults = await Promise.allSettled([
      fetchText("https://www.bing.com/search?format=rss&q=" + q)
        .then((body) => parseRss(body, "Bing · " + market.label)),
      fetchText("https://html.duckduckgo.com/html/?q=" + q)
        .then(parseDuckDuckGo),
    ]);
    const candidates = engineResults.flatMap((result) =>
      result.status === "fulfilled" ? result.value : []
    );
    return { market, candidates };
  });
  const [settled, keywordIdeas] = await Promise.all([
    Promise.allSettled(searchJobs),
    keywordSuggestions(query),
  ]);
  const byMarket = new Map<string, ProductListing[]>();
  const allListings: ProductListing[] = [];
  for (const item of settled) {
    if (item.status !== "fulfilled") continue;
    const { market, candidates } = item.value;
    const unique = new Map<string, SearchResult>();
    for (const candidate of candidates) {
      try {
        const url = new URL(candidate.url);
        if (!marketplaceForUrl(url) || marketplaceForUrl(url)?.key !== market.key ||
            !isProductDetailUrl(url, market.key) || !isRelevantResult(candidate, query)) continue;
        unique.set(url.href, { ...candidate, url: url.href });
      } catch { /* Ignore malformed search URLs. */ }
    }
    const evidence = await Promise.all([...unique.values()].slice(0, 3)
      .map((candidate) => fetchProductEvidence(candidate, market, query)));
    const listings = evidence.filter((entry): entry is ProductListing => Boolean(entry));
    byMarket.set(market.key, listings);
    allListings.push(...listings);
  }
  const marketplaceCoverage = marketplaceDefinitions.map((market) => ({
    key: market.key,
    label: market.label,
    resultCount: byMarket.get(market.key)?.length ?? 0,
  }));
  const uniqueListings = [...new Map(allListings.map((item) => [item.url, item])).values()];
  return { results: uniqueListings.slice(0, 12), keywordIdeas, marketplaceCoverage };
}

function buildFreeReport(input: {
  query: string; marketplaceName: string; category: string; currency: string;
  budget: number | null; unitCost: number | null; targetMargin: number | null;
}, research: {
  results: ProductListing[];
  keywordIdeas: string[];
  marketplaceCoverage: MarketplaceCoverage[];
}): string {
  const { results, keywordIdeas, marketplaceCoverage } = research;
  const priced = results.filter((item) => item.price !== null);
  const pageVerified = results.filter((item) => item.pageVerified);
  const lines = [
    "# ProfitLens Ürün Radarı",
    "",
    "## Kısa karar özeti",
    results.length
      ? results.length + " ürün listeleme bağlantısı ürün adı/model eşleşmesiyle bulundu. " +
        priced.length + " sayfada yapılandırılmış fiyat bilgisi, " + pageVerified.length + " sayfada ürün verisi doğrulandı."
      : "Bu ürün için doğrulanabilir pazaryeri ürün listelemesi bulunamadı. Bu raporla alım kararı vermeyin.",
    "",
    "## Ürün listelemeleri",
    results.length ? "Yalnızca ürün detay sayfası biçimindeki ve ürün adı/modeliyle eşleşen bağlantılar listelenir." :
      "Arama sonuçları ürün kimliği ve ürün sayfası doğrulamasını geçemedi.",
    ...results.map((item) => "- " + item.marketplace + " — " + item.title +
      (item.price !== null ? " — " + item.price + " " + (item.currency || input.currency) : " — fiyat okunamadı") +
      (item.availability ? " — " + item.availability : "") +
      (item.rating !== null ? " — puan " + item.rating : "") +
      (item.reviewCount !== null ? " — " + item.reviewCount + " yorum/değerlendirme" : "") +
      " — " + item.url),
    "",
    "## Pazaryeri karşılaştırması",
    ...marketplaceCoverage.map((item) => "- " + item.label + ": " + item.resultCount + " eşleşen ürün sayfası"),
    "",
    "## İlgili aramalar",
    ...(keywordIdeas.length ? keywordIdeas.map((idea) => "- " + idea) : ["Ürün kimliğiyle yeterince eşleşen arama önerisi bulunamadı."]),
    "",
    "## Kârlılık",
    input.unitCost === null
      ? "Alış maliyeti girilmedi. Net katkı hesaplanamaz."
      : "Girilen birim alış maliyeti: " + input.unitCost + " " + input.currency + ".",
    priced.length
      ? "Yapılandırılmış veriden okunan fiyatlar listeleme fiyatıdır; satıcının ödeme adımındaki nihai fiyatı, kargo ve kupon koşulları farklı olabilir."
      : "Pazaryeri sayfalarından güvenilir yapılandırılmış fiyat okunamadı. Satış fiyatı varsayımı kullanıcı tarafından girilmelidir.",
    input.targetMargin === null ? "Hedef marj girilmedi." : "Hedef net marj: " + input.targetMargin + "%.",
    "",
    "## Riskler",
    "- Listeleme fiyatı satış adedi, talep veya gerçekleşmiş satış kanıtı değildir.",
    "- Stok ve fiyat bilgisi sayfa erişimine ve yayınlanan yapılandırılmış veriye bağlıdır; anlık garanti edilmez.",
    "- Komisyon, kargo, vergi, reklam ve iade giderleri dahil edilmeden net kâr hesaplanamaz.",
    "- Ürün sayfası erişime kapalıysa fiyat veya stok bilgisi tahmin edilmez.",
    "",
    "Araştırma modu: ücretsiz açık web araması ve erişilebilen ürün sayfalarının yapılandırılmış verisi. Satış hacmi veya talep uydurulmaz."
  ];
  return lines.join("\n");
}
Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json(405, { error: "method_not_allowed" });

  const authorization = req.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) return json(401, { error: "missing_bearer_token" });

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  if (!supabaseUrl || !anonKey) return json(503, { error: "server_configuration_missing" });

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

  const query = normalizeResearchTerm(boundedText(body.query, 180));
  const marketplace = boundedText(body.marketplace, 40).toLowerCase() || "trendyol";
  const category = normalizeResearchTerm(boundedText(body.category, 100));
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
  if (recent.length >= 3) return json(429, {
    error: "research_rate_limit_reached",
    retry_after_seconds: Math.ceil((10 * 60 * 1000 - (now - recent[0])) / 1000),
  });
  recent.push(now);
  recentRequests.set(userData.user.id, recent);

  const marketplaceNames: Record<string, string> = {
    trendyol: "Trendyol Türkiye", hepsiburada: "Hepsiburada Türkiye",
    amazon_tr: "Amazon Türkiye", n11: "n11 Türkiye",
    pazarama: "Pazarama Türkiye", general: "Türkiye e-ticaret pazarı genelinde",
  };
  const input = { query, marketplaceName: marketplaceNames[marketplace], category, currency, budget, unitCost, targetMargin };

  try {
    // Free mode is the default: no OpenAI/Gemini/Groq key and no paid search credits.
    // An optional paid OpenAI path remains available only when explicitly requested.
    const requestedProvider = boundedText(body.provider, 20).toLowerCase();
    const openAiKey = Deno.env.get("OPENAI_API_KEY");
    if (requestedProvider === "openai") {
      if (!openAiKey) return json(503, { error: "openai_provider_not_configured" });
      const { data: allowed, error: quotaError } = await auth.rpc("consume_radar_ai_quota");
      if (quotaError) return json(500, { error: "quota_check_failed" });
      if (!allowed) return json(429, { error: "ai_daily_limit_reached", limit: 10 });
      const model = Deno.env.get("OPENAI_RESEARCH_MODEL") || Deno.env.get("OPENAI_MODEL") || "gpt-6.3-astra";
      const prompt = [
        "You are ProfitLens Product Radar, a conservative e-commerce market research analyst.",
        "Research current public web sources. Return a Turkish report with sections: Yönetici özeti; Ürün ve pazar sinyalleri; Rakip/fiyat görünümü; Birim ekonomi; Riskler; Test planı; Kaynaklar.",
        "Never invent sales volume, revenue, market share, search volume, competitor count or prices. Distinguish public asking prices from completed sales. Cite every factual claim with a source URL.",
        "Use only supplied costs. If missing, provide formulas. End with a confidence level and missing evidence.",
        JSON.stringify(input),
      ].join("\n");
      const response = await fetch("https://api.openai.com/v1/responses", {
        method: "POST",
        headers: { Authorization: "Bearer " + openAiKey, "Content-Type": "application/json" },
        body: JSON.stringify({
          model, tools: [{ type: "web_search", search_context_size: "medium" }],
          tool_choice: "required", max_tool_calls: 5, input: prompt, max_output_tokens: 2800,
        }),
        signal: AbortSignal.timeout(90000),
      });
      if (!response.ok) return json(502, { error: "research_provider_failed", status: response.status });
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
            if (annotation.url.startsWith("https://")) sources.set(annotation.url, {
              url: annotation.url,
              title: typeof annotation.title === "string" ? annotation.title.slice(0, 240) : annotation.url,
            });
          }
        }
      }
      const report = textParts.join("\n").trim();
      if (!report) return json(502, { error: "empty_research_report" });
      return json(200, {
        report, sources: [...sources.values()].slice(0, 20),
        metadata: { marketplace, currency, generated_at: new Date().toISOString(), evidence_mode: "openai_web_search", provider: "openai" },
      });
    }

    const research = await freeWebResearch(query, category);
    const report = buildFreeReport(input, research);
    return json(200, {
      report,
      sources: research.results.map(({ title, url, marketplace: sourceMarketplace, price, currency: priceCurrency, availability, rating, reviewCount, pageVerified }) => ({ title, url, marketplace: sourceMarketplace, price, currency: priceCurrency, availability, rating, review_count: reviewCount, page_verified: pageVerified })),
      metadata: {
        marketplace, currency, generated_at: new Date().toISOString(),
        evidence_mode: "free_public_search", provider: "open-source-compatible-free",
        search_results: research.results.length,
        verified_product_pages: research.results.filter((item) => item.pageVerified).length,
        priced_product_pages: research.results.filter((item) => item.price !== null).length,
        keyword_ideas: research.keywordIdeas.length,
        marketplace_coverage: research.marketplaceCoverage,
        normalized_query: [query, category].filter(Boolean).join(" "),
        relevance_filter: true,
      },
    });
  } catch (error) {
    return json(502, {
      error: "free_research_unavailable",
      message: error instanceof Error ? error.message.slice(0, 180) : "search_unavailable",
    });
  }
});
