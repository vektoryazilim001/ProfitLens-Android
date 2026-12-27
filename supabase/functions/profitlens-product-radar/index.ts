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

function fold(s: string) {
  return s.toLocaleLowerCase("tr-TR").replace(/ı/g, "i").normalize("NFD").replace(/\p{Diacritic}/gu, "");
}

function tokens(q: string) {
  return [...new Set(fold(q).split(/[^a-z0-9]+/).filter(t => t.length >= 2))];
}

function overlap(text: string, query: string): number {
  const wanted = tokens(query);
  if (!wanted.length) return 0;
  const found = new Set(fold(text).split(/[^a-z0-9]+/).filter(Boolean));
  return wanted.filter(t => found.has(t) || [...found].some(c => c.includes(t) || t.includes(c))).length / wanted.length;
}

function match(text: string, query: string, mode: "strict" | "broad"): boolean {
  const score = overlap(text, query);
  return mode === "strict" ? score === 1 : score >= 0.55;
}

function iqrFilter(prices: number[]): number[] {
  if (prices.length < 4) return prices;
  const sorted = [...prices].sort((a, b) => a - b);
  const q1 = sorted[Math.floor(sorted.length * 0.25)];
  const q3 = sorted[Math.floor(sorted.length * 0.75)];
  const iqr = q3 - q1;
  const lo = q1 - 1.5 * iqr;
  const hi = q3 + 1.5 * iqr;
  return sorted.filter(p => p >= lo && p <= hi);
}

function median(nums: number[]): number {
  if (!nums.length) return 0;
  const s = [...nums].sort((a, b) => a - b);
  const m = Math.floor(s.length / 2);
  return s.length % 2 ? s[m] : (s[m - 1] + s[m]) / 2;
}

function marketSummary(prices: number[]) {
  const clean = iqrFilter(prices.filter(p => p > 0));
  if (!clean.length) return { minPrice: null, medianPrice: null, averagePrice: null, maxPrice: null, sampleCount: 0, confidence: "low" as const };
  const avg = clean.reduce((a, b) => a + b, 0) / clean.length;
  const conf = clean.length >= 5 ? "high" : clean.length >= 2 ? "medium" : "low";
  return {
    minPrice: Math.round(Math.min(...clean) * 100) / 100,
    medianPrice: Math.round(median(clean) * 100) / 100,
    averagePrice: Math.round(avg * 100) / 100,
    maxPrice: Math.round(Math.max(...clean) * 100) / 100,
    sampleCount: clean.length,
    confidence: conf as "high" | "medium" | "low",
  };
}

async function fetchText(url: string): Promise<string> {
  const r = await fetch(url, {
    headers: { "User-Agent": "Mozilla/5.0 (compatible; ProfitLensResearch/1.0)", Accept: "text/html,application/rss+xml,*/*" },
    signal: AbortSignal.timeout(8000),
  });
  if (!r.ok) throw new Error("HTTP " + r.status);
  return (await r.text()).slice(0, 1_200_000);
}

const markets = [
  { key: "trendyol", label: "Trendyol", domain: "trendyol.com" },
  { key: "hepsiburada", label: "Hepsiburada", domain: "hepsiburada.com" },
  { key: "amazon_tr", label: "Amazon TR", domain: "amazon.com.tr" },
  { key: "n11", label: "n11", domain: "n11.com" },
];

function isProductUrl(url: URL, key: string): boolean {
  const p = url.pathname.toLowerCase();
  if (key === "amazon_tr") return /\/(?:dp|gp\/product)\//i.test(p);
  if (key === "trendyol") return /-p-\d+/i.test(p);
  if (key === "hepsiburada") return /(?:-p-|\/urun\/)/i.test(p);
  if (key === "n11") return /\/urun\//i.test(p) || /-p-\d+/i.test(p);
  return false;
}

function parseJsonLdPrice(html: string): { price: number | null; title: string; rating: number | null; reviews: number | null } {
  const scripts = [...html.matchAll(/<script[^>]+type=["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/gi)];
  for (const m of scripts) {
    try {
      const data = JSON.parse(m[1]);
      const nodes = Array.isArray(data) ? data : data["@graph"] || [data];
      for (const node of nodes) {
        const types = [].concat(node["@type"] || []);
        if (!types.some((t: string) => String(t).toLowerCase() === "product")) continue;
        const offer = Array.isArray(node.offers) ? node.offers[0] : node.offers;
        const price = Number(offer?.price || offer?.lowPrice || 0);
        return {
          price: price > 0 ? price : null,
          title: String(node.name || "").slice(0, 180),
          rating: Number(node.aggregateRating?.ratingValue) || null,
          reviews: Number(node.aggregateRating?.reviewCount) || null,
        };
      }
    } catch { /* ignore */ }
  }
  return { price: null, title: "", rating: null, reviews: null };
}

async function searchMarket(query: string, mode: "strict" | "broad") {
  const results: any[] = [];
  for (const market of markets) {
    const q = encodeURIComponent(`site:${market.domain} "${query}"`);
    try {
      const rss = await fetchText(`https://www.bing.com/search?format=rss&q=${q}`);
      const items = [...rss.matchAll(/<item[\s\S]*?<link>([^<]+)<\/link>[\s\S]*?<title>([^<]+)<\/title>/gi)];
      for (const item of items.slice(0, 6)) {
        try {
          const url = new URL(item[1].trim());
          if (!url.hostname.includes(market.domain) || !isProductUrl(url, market.key)) continue;
          const title = item[2].trim();
          if (!match(title, query, mode)) continue;
          let price = null, rating = null, reviews = null;
          try {
            const page = await fetchText(url.href);
            const parsed = parseJsonLdPrice(page);
            price = parsed.price;
            rating = parsed.rating;
            reviews = parsed.reviews;
          } catch { /* page fetch optional */ }
          results.push({
            marketplace: market.label,
            title,
            url: url.href,
            price,
            currency: "TRY",
            rating,
            review_count: reviews,
            availability: null,
          });
        } catch { /* skip bad url */ }
      }
    } catch { /* market search failed */ }
  }
  return results.slice(0, 12);
}

async function analyzeUrl(rawUrl: string) {
  try {
    const url = new URL(rawUrl);
    const host = url.hostname;
    const market = markets.find(m => host.includes(m.domain))?.label || "Pazaryeri";
    const html = await fetchText(url.href);
    const parsed = parseJsonLdPrice(html);
    return {
      marketplace: market,
      title: parsed.title || "Ürün",
      url: url.href,
      price: parsed.price,
      currency: "TRY",
      rating: parsed.rating,
      review_count: parsed.reviews,
      error: null,
    };
  } catch (e) {
    return { error: "url_parse_failed", message: String(e) };
  }
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json(405, { error: "method_not_allowed" });

  const auth = req.headers.get("Authorization");
  if (!auth?.startsWith("Bearer ")) return json(401, { error: "missing_bearer_token" });

  const url = Deno.env.get("SUPABASE_URL");
  const key = Deno.env.get("SUPABASE_ANON_KEY");
  if (!url || !key) return json(503, { error: "config_missing" });

  const supabase = createClient(url, key, { global: { headers: { Authorization: auth } } });
  const { data: { user }, error } = await supabase.auth.getUser();
  if (error || !user) return json(401, { error: "invalid_token" });

  let body: any;
  try { body = await req.json(); } catch { return json(400, { error: "invalid_json" }); }

  const mode = body.mode === "url" ? "url" : "search";
  const matchMode: "strict" | "broad" = body.matchMode === "strict" ? "strict" : "broad";

  if (mode === "url") {
    const u = String(body.url || "").trim();
    if (!u) return json(400, { error: "missing_url" });
    const analysis = await analyzeUrl(u);
    return json(200, { mode: "url", analysis, status: analysis.error ? "error" : "ok" });
  }

  const query = String(body.query || "").trim().slice(0, 180);
  if (!query) return json(400, { error: "missing_query" });

  const listings = await searchMarket(query, matchMode);
  const prices = listings.map(l => Number(l.price)).filter(p => p > 0);
  const summary = marketSummary(prices);

  return json(200, {
    mode: "search",
    matchMode,
    query,
    sources: listings,
    marketSummary: summary,
    metadata: {
      search_results: listings.length,
      verified_product_pages: listings.filter(l => l.price).length,
      sample_count: summary.sampleCount,
      confidence: summary.confidence,
    },
  });
});
