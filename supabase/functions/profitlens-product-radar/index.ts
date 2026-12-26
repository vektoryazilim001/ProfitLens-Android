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
  return value.trim().replace(/\s+/g, " ")
    .replace(/havıt/gi, "havit")
    .replace(/fuxy/gi, "fuxi")
    .replace(/kulkaklık/gi, "kulaklık")
    .replace(/kulkaklik/gi, "kulaklık");
}
function foldSearchText(value: string): string {
  return value.toLocaleLowerCase("tr-TR").replace(/ı/g, "i")
    .normalize("NFD").replace(/\p{Diacritic}/gu, "");
}
function relevanceTokens(query: string, category: string): string[] {
  const ignored = new Set(["fiyat","urun","satin","al","yorum","inceleme","turkiye","trend","talep"]);
  return [...new Set(foldSearchText(query + " " + category)
    .split(/[^a-z0-9]+/).filter((token) => token.length >= 2 && !ignored.has(token)))];
}
function isRelevantResult(item: SearchResult, query: string, category: string): boolean {
  const tokens = relevanceTokens(query, category);
  if (!tokens.length) return true;
  const haystack = foldSearchText(item.title + " " + item.snippet);
  const matches = tokens.filter((token) => haystack.includes(token)).length;
  const required = tokens.length >= 4 ? 2 : 1;
  return matches >= required;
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
      const key = clean.toLocaleLowerCase("tr-TR");
      if (clean.length >= 3 && key !== query.toLocaleLowerCase("tr-TR")) ideas.set(key, clean);
    }
  }
  return [...ideas.values()].slice(0, 10);
}

async function freeWebResearch(query: string, category: string, marketplace: string): Promise<{
  results: SearchResult[];
  keywordIdeas: string[];
  marketplaceCoverage: MarketplaceCoverage[];
}> {
  const site = marketplace === "trendyol" ? "site:trendyol.com"
    : marketplace === "hepsiburada" ? "site:hepsiburada.com"
    : marketplace === "amazon_tr" ? "site:amazon.com.tr"
    : marketplace === "n11" ? "site:n11.com"
    : marketplace === "pazarama" ? "site:pazarama.com"
    : "";
  const productQuery = [query, category].filter(Boolean).join(" ");
  const searches = [
    { query: [site, '"' + query + '"', category, "fiyat"].filter(Boolean).join(" ") },
    { query: productQuery + " ürün inceleme satın al" },
  ];
  const searchJobs: Promise<SearchResult[]>[] = [];
  for (const search of searches) {
    const q = encodeURIComponent(search.query);
    searchJobs.push(fetchText("https://www.bing.com/search?format=rss&q=" + q).then((body) => parseRss(body, "Bing")));
    searchJobs.push(fetchText("https://www.google.com/search?output=rss&q=" + q).then((body) => parseRss(body, "Google RSS")));
    searchJobs.push(fetchText("https://html.duckduckgo.com/html/?q=" + q).then(parseDuckDuckGo));
  }

  const marketplaces = [
    { key: "trendyol", label: "Trendyol", domain: "trendyol.com" },
    { key: "hepsiburada", label: "Hepsiburada", domain: "hepsiburada.com" },
    { key: "amazon_tr", label: "Amazon Türkiye", domain: "amazon.com.tr" },
    { key: "n11", label: "n11", domain: "n11.com" },
    { key: "pazarama", label: "Pazarama", domain: "pazarama.com" },
  ];
  const marketplaceJobs = marketplaces.map(async (item) => {
    const q = encodeURIComponent("site:" + item.domain + " " + productQuery);
    const body = await fetchText("https://www.bing.com/search?format=rss&q=" + q);
    return { key: item.key, label: item.label, results: parseRss(body, "Bing · " + item.label).slice(0, 5) };
  });

  const [searchSettled, marketplaceSettled, keywordIdeas] = await Promise.all([
    Promise.allSettled(searchJobs),
    Promise.allSettled(marketplaceJobs),
    keywordSuggestions(query),
  ]);
  const unique = new Map<string, SearchResult>();
  for (const result of searchSettled) {
    if (result.status !== "fulfilled") continue;
    for (const item of result.value) {
      try {
        const url = new URL(item.url);
        if (url.protocol !== "https:" || unique.has(url.href) || !isRelevantResult(item, query, category)) continue;
        unique.set(url.href, { ...item, url: url.href });
      } catch { /* Ignore malformed search results. */ }
    }
  }
  const marketplaceCoverage: MarketplaceCoverage[] = [];
  for (const result of marketplaceSettled) {
    if (result.status !== "fulfilled") continue;
    const relevantResults = result.value.results.filter((item) => isRelevantResult(item, query, category));
    marketplaceCoverage.push({
      key: result.value.key,
      label: result.value.label,
      resultCount: relevantResults.length,
    });
    for (const item of relevantResults) {
      try {
        const url = new URL(item.url);
        if (url.protocol !== "https:" || unique.has(url.href)) continue;
        unique.set(url.href, { ...item, url: url.href });
      } catch { /* Ignore malformed marketplace results. */ }
    }
  }
  return {
    results: [...unique.values()].slice(0, 24),
    keywordIdeas,
    marketplaceCoverage,
  };
}

function buildFreeReport(input: {
  query: string; marketplaceName: string; category: string; currency: string;
  budget: number | null; unitCost: number | null; targetMargin: number | null;
}, research: {
  results: SearchResult[];
  keywordIdeas: string[];
  marketplaceCoverage: MarketplaceCoverage[];
}): string {
  const { results, keywordIdeas, marketplaceCoverage } = research;
  const engines = new Set(results.map((item) => item.engine.split(" · ")[0]));
  const lines = [
    "# ProfitLens Ürün Fırsat Raporu",
    "",
    "## Yönetici özeti",
    results.length
      ? "Ücretsiz açık web kaynaklarından " + results.length + " farklı bağlantı toplandı. " + keywordIdeas.length + " ilişkili arama fikri ve " + marketplaceCoverage.filter((item) => item.resultCount > 0).length + "/5 pazaryerinde indekslenmiş sonuç bulundu. Bu bir ön elemedir; satış adedi veya kesin talep ölçümü değildir."
      : "Arama motorları bu isteğe kullanılabilir sonuç döndürmedi. Bu nedenle pazar hakkında doğrulanmış bir sonuç üretilemiyor.",
    "",
    "## Araştırma kapsamı",
    "- Ürün / anahtar kelime: " + input.query,
    "- Hedef pazaryeri: " + input.marketplaceName,
    "- Kategori: " + (input.category || "Belirtilmedi"),
    "- Rapor para birimi: " + input.currency,
    "- Bütçe: " + (input.budget === null ? "Belirtilmedi" : input.budget + " " + input.currency),
    "- Birim tedarik maliyeti: " + (input.unitCost === null ? "Belirtilmedi" : input.unitCost + " " + input.currency),
    "- Hedef net marj: " + (input.targetMargin === null ? "Belirtilmedi" : input.targetMargin + "%"),
    "- Çalışan arama motoru sayısı: " + engines.size,
    "",
    "## İlgili anahtar kelimeler",
    keywordIdeas.length
      ? "Arama motorlarının otomatik tamamlama önerileri. Bunlar arama hacmi veya satın alma niyeti ölçümü değildir:"
      : "Bu sorgu için otomatik tamamlama önerisi alınamadı.",
    ...keywordIdeas.map((idea) => "- " + idea),
    "",
    "## Çoklu pazaryeri görünümü",
    "Aşağıdaki sayılar satıcı veya ürün adedi değildir; Bing'in ilgili alan adında indekslediği bağlantı sayısıdır:",
    ...marketplaceCoverage.map((item) => "- " + item.label + ": " + item.resultCount + " indekslenmiş bağlantı"),
    "",
    "## Ürün ve pazar sinyalleri",
    results.length
      ? "Aşağıdaki başlıklar arama motorlarının indekslediği herkese açık sayfalardan alınmıştır. Arama sonucu görünürlüğü, satış veya talep kanıtı olarak yorumlanmamalıdır."
      : "Sonuç bulunamadı. Farklı bir ürün adı veya daha dar bir kategoriyle tekrar deneyin.",
    "",
  ];
  for (const [index, item] of results.entries()) {
    lines.push((index + 1) + ". **" + item.title + "** (" + item.engine + ")");
    if (item.snippet) lines.push("   " + item.snippet);
    lines.push("   Kaynak: " + item.url);
  }
  lines.push(
    "",
    "## Rakip ve fiyat görünümü",
    "Bu tarama farklı pazaryerlerinde herkese açık listeleme bağlantıları bulmaya çalışır. İndekslenmiş bağlantı sayısı rakip sayısı değildir. Sayfaların güncel satış fiyatını, stok durumunu, satıcı sayısını veya tamamlanmış satışları doğrulamaz. Karşılaştırma için kaynak sayfalarını açıp fiyat, kargo, yorum sayısı ve satıcı koşullarını ayrıca kontrol edin.",
    "",
    "## Birim ekonomi",
    input.unitCost === null
      ? "Birim tedarik maliyeti girilmedi. Net katkı = satış fiyatı − komisyon − kargo − reklam − vergi − tedarik maliyeti − diğer giderler."
      : "Birim tedarik maliyeti: " + input.unitCost + " " + input.currency + ". Net katkıyı hesaplamak için satış fiyatı, pazaryeri komisyonu, kargo, reklam, vergi ve iade maliyetleri de gereklidir.",
    input.targetMargin === null ? "Hedef marj belirtilmedi." : "Hedef net marj: " + input.targetMargin + "%. Gerçekleşebilirliği tüm giderler girildikten sonra hesaplayın.",
    "",
    "## Riskler",
    "- Arama motoru sonuçları eksik, kişiselleştirilmiş veya güncelliğini yitirmiş olabilir.",
    "- Otomatik tamamlama önerileri arama hacmini veya satın alma niyetini göstermez.",
    "- İndekslenmiş bağlantı sayısı satıcı, ürün veya satış adedi değildir.",
    "- Yorumlar, sıralamalar ve arama görünürlüğü satış adedini göstermez.",
    "- Bu sürüm özel satıcı paneli verilerine erişmez; stok veya fiyatı gerçek zamanlı garanti etmez.",
    "- Otomatik arama bazı sitelerde engellenebilir; sitelerin kullanım şartlarına uyulmalıdır.",
    "",
    "## Test planı",
    "- İlk 5-10 rakip listelemeyi manuel açıp fiyat, teslimat, yorum ve satıcı koşullarını kaydedin.",
    "- İlgili anahtar kelimeleri ayrı ayrı arayıp gerçek ürün listelemelerini doğrulayın.",
    "- Tedarik maliyeti ve tüm satış giderlerini ProfitLens hesaplayıcısına girin.",
    "- Küçük adetli bir test satışından dönüşüm ve iade oranını ölçmeden yüksek stok alımı yapmayın.",
    "",
    "## Güven seviyesi",
    results.length >= 8 && engines.size >= 2
      ? "Düşük-orta: birden fazla arama kaynağı ve pazaryeri bağlantısı bulundu; ticari talebi doğrulamaz."
      : "Düşük: sınırlı veya tek kaynağa dayalı sonuç bulundu. Karar vermeden önce ek kanıt toplayın.",
    "",
    "## Kaynaklar",
    results.length ? "Her bağlantı yukarıdaki bulgu maddesinde listelenmiştir." : "Bu çalışmada doğrulanabilir kaynak bulunamadı.",
    "",
    "Araştırma modu: ücretsiz açık web araması ve otomatik tamamlama. Ücretli arama kredisi veya yapay zekâ API'si kullanılmadı."
  );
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

    const research = await freeWebResearch(query, category, marketplace);
    const report = buildFreeReport(input, research);
    return json(200, {
      report,
      sources: research.results.map(({ title, url, engine }) => ({ title, url, engine })),
      metadata: {
        marketplace, currency, generated_at: new Date().toISOString(),
        evidence_mode: "free_public_search", provider: "open-source-compatible-free",
        search_results: research.results.length,
        keyword_ideas: research.keywordIdeas.length,
        marketplace_coverage: research.marketplaceCoverage,\n        normalized_query: [query, category].filter(Boolean).join(" "),\n        relevance_filter: true,
      },
    });
  } catch (error) {
    return json(502, {
      error: "free_research_unavailable",
      message: error instanceof Error ? error.message.slice(0, 180) : "search_unavailable",
    });
  }
});
