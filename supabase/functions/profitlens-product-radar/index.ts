import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

function json(httpStatus: number, body: unknown) {
  const payload = body && typeof body === "object" && !Array.isArray(body)
    ? { ...(body as Record<string, unknown>) }
    : { data: body };
  if (!("status" in payload)) payload.status = httpStatus >= 200 && httpStatus < 300 ? "ok" : "error";
  if (httpStatus >= 400 && !("httpStatus" in payload)) payload.httpStatus = httpStatus;
  return new Response(JSON.stringify(payload), { status: 200, headers: cors });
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
    headers: {
      "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
      "Accept": "text/html,application/rss+xml,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
      "Accept-Language": "tr-TR,tr;q=0.9,en-US;q=0.7,en;q=0.6",
    },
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

function decodeHtml(value: string): string {
  return value.replace(/&amp;/g, "&").replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&lt;/g, "<").replace(/&gt;/g, ">");
}
function queryVariants(query: string): string[] {
  const clean=query.replace(/["']/g," ").replace(/\s+/g," ").trim();
  const words=clean.split(" ").filter(Boolean);
  return [...new Set([`"${clean}"`,clean,words.slice(0,6).join(" ")])].filter(Boolean).slice(0,3);
}
function extractSearchResults(body: string, engine: "bing" | "duckduckgo"): {url:string;title:string}[] {
  const results:{url:string;title:string}[]=[];
  if(engine==="bing"){
    for(const item of body.matchAll(/<item[\s\S]*?<link>([^<]+)<\/link>[\s\S]*?<title>([^<]+)<\/title>[\s\S]*?<\/item>/gi)){
      results.push({url:decodeHtml(item[1].trim()),title:decodeHtml(item[2].replace(/<[^>]+>/g,"").trim())});
    }
  }else{
    for(const item of body.matchAll(/<a[^>]+class="result__a"[^>]+href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/gi)){
      try{
        const parsed=new URL(decodeHtml(item[1]));
        results.push({url:parsed.searchParams.get("uddg")||parsed.href,title:decodeHtml(item[2].replace(/<[^>]+>/g,"").trim())});
      }catch{}
    }
  }
  return results;
}
async function searchMarket(query: string, mode: "strict" | "broad", marketplace: string, category: string) {
  const all=new Map<string,any>();
  const variants=queryVariants([query,category].filter(Boolean).join(" "));
  const selectedMarkets=marketplace==="general"?markets:markets.filter(market=>market.key===marketplace);
  const perMarket=await Promise.all(selectedMarkets.map(async market=>{
    const candidateMap=new Map<string,{url:string;title:string}>();
    const jobs=variants.flatMap(variant=>{
      const q=encodeURIComponent(`site:${market.domain} ${variant}`);
      return [
        fetchText(`https://www.bing.com/search?format=rss&q=${q}`).then(body=>extractSearchResults(body,"bing")),
        fetchText(`https://html.duckduckgo.com/html/?q=${q}`).then(body=>extractSearchResults(body,"duckduckgo"))
      ];
    });
    const settled=await Promise.allSettled(jobs);
    for(const result of settled){
      if(result.status!=="fulfilled")continue;
      for(const candidate of result.value){
        try{
          const url=new URL(candidate.url);
          if(url.protocol!=="https:"||(url.hostname!==market.domain&&!url.hostname.endsWith("."+market.domain))||!isProductUrl(url,market.key))continue;
          if(!match(candidate.title+" "+url.pathname,query,mode))continue;
          candidateMap.set(url.href,{url:url.href,title:candidate.title});
        }catch{}
      }
    }
    const evidence=await Promise.all([...candidateMap.values()].slice(0,3).map(async candidate=>{
      let price=null,rating=null,reviews=null,title=candidate.title;
      try{
        const response=await fetch(candidate.url,{
          headers:{"User-Agent":"Mozilla/5.0 (compatible; ProfitLensResearch/2.0)","Accept":"text/html"},
          redirect:"manual",signal:AbortSignal.timeout(8000)
        });
        if(!response.ok)throw new Error("Product page unavailable");
        const page=(await response.text()).slice(0,1_200_000);
        const parsed=parseJsonLdPrice(page);
        if(parsed.title&&match(parsed.title,query,mode))title=parsed.title;
        price=parsed.price;rating=parsed.rating;reviews=parsed.reviews;
      }catch{}
      return {marketplace:market.label,title,url:candidate.url,price,currency:"TRY",rating,review_count:reviews,availability:null};
    }));
    return evidence;
  }));
  for(const listings of perMarket)for(const item of listings)all.set(item.url,item);
  return [...all.values()].slice(0,20);
}
function safeMarketplaceProductUrl(raw: string): {url:URL;market:typeof markets[number]} | null {
  try {
    const url = new URL(raw);
    if (url.protocol !== "https:" || url.username || url.password || url.port) return null;
    const market = markets.find(item => url.hostname === item.domain || url.hostname.endsWith("." + item.domain));
    if (!market || !isProductUrl(url, market.key)) return null;

    // Product identifiers are in the path for supported marketplaces; query strings
    // commonly contain campaign, merchant, boutique and analytics parameters.
    const trackingKeys = /^(utm_.+|gclid|fbclid|yclid|boutiqueid|merchantid|campaignid|advertisingid|trackingid|ref|ref_|affid|affiliateid|source|storeid|sellerid|clickid)$/i;
    for (const key of [...url.searchParams.keys()]) {
      if (trackingKeys.test(key) || /^(boutique|merchant|campaign|tracking|affiliate|referral)/i.test(key)) {
        url.searchParams.delete(key);
      }
    }
    url.hash = "";
    return {url, market};
  } catch {
    return null;
  }
}

function productNameFromSlug(url: URL): string {
  const lastSegment = decodeURIComponent(url.pathname.split("/").filter(Boolean).pop() || "")
    .replace(/\.html?$/i, "")
    .replace(/-p-\d+.*$/i, "")
    .replace(/-\d{5,}.*$/i, "")
    .replace(/\b(?:dp|gp-product)\b/gi, " ")
    .replace(/[^\p{L}\p{N}]+/gu, " ")
    .replace(/\s+/g, " ")
    .trim();
  const cleaned = lastSegment
    .replace(/\b(?:trendyol|hepsiburada|amazon|n11|urun|product)\b/gi, " ")
    .replace(/\s+/g, " ")
    .trim();
  return cleaned.slice(0, 140);
}

async function analyzeUrl(rawUrl: string, matchMode: "strict" | "broad") {
  const safe = safeMarketplaceProductUrl(rawUrl);
  if (!safe) {
    return {
      error: "unsupported_or_invalid_product_url",
      message: "Yalnızca HTTPS Trendyol, Hepsiburada, Amazon Türkiye ve n11 ürün bağlantıları desteklenir.",
    };
  }

  const normalizedUrl = safe.url.href;
  try {
    const response = await fetch(normalizedUrl, {
      headers: {
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
        "Accept-Language": "tr-TR,tr;q=0.9,en-US;q=0.7,en;q=0.6",
      },
      redirect: "follow",
      signal: AbortSignal.timeout(8000),
    });

    if (response.status === 403 || response.status === 404) {
      const slugQuery = productNameFromSlug(safe.url);
      if (slugQuery.length >= 3) {
        try {
          const listings = await searchMarket(slugQuery, "broad", safe.market.key, "");
          const prices = listings.map(item => Number(item.price)).filter(price => Number.isFinite(price) && price > 0);
          const summary = marketSummary(prices);
          return {
            marketplace: safe.market.label,
            title: slugQuery,
            url: normalizedUrl,
            price: null,
            currency: "TRY",
            rating: null,
            review_count: null,
            page_verified: false,
            fallback_used: true,
            fallback_reason: response.status,
            fallback_query: slugQuery,
            sources: listings,
            marketSummary: summary,
            error: null,
            message: listings.length
              ? "Ürün sayfası doğrudan erişimi engelledi; bağlantıdaki ürün adıyla piyasa ilanları tarandı."
              : "Ürün sayfası doğrudan erişimi engelledi; bağlantıdaki ürün adıyla arama yapıldı ancak doğrulanabilir ilan bulunamadı.",
          };
        } catch (fallbackError) {
          console.error("URL slug fallback failed:", fallbackError);
          return {
            error: "url_fallback_failed",
            message: "Ürün sayfasına erişilemedi ve bağlantıdaki ürün adıyla piyasa taraması tamamlanamadı.",
            fallback_used: true,
          };
        }
      }
      return {
        error: "product_page_blocked",
        message: "Ürün sayfası erişimi engelledi ve bağlantıdan yeterli ürün adı çıkarılamadı.",
        fallback_used: false,
      };
    }

    if (!response.ok) {
      return {
        error: "product_page_unavailable",
        message: `Ürün sayfası HTTP ${response.status} yanıtı verdi. Fiyat doğrulanamadı.`,
      };
    }

    const html = (await response.text()).slice(0, 1_200_000);
    const parsed = parseJsonLdPrice(html);
    return {
      marketplace: safe.market.label,
      title: parsed.title || productNameFromSlug(safe.url) || "Ürün sayfası",
      url: normalizedUrl,
      price: parsed.price,
      currency: "TRY",
      rating: parsed.rating,
      review_count: parsed.reviews,
      page_verified: Boolean(parsed.title),
      fallback_used: false,
      error: null,
    };
  } catch (error) {
    console.error("URL product analysis failed:", error);
    // Network failures also get a slug-based search attempt.
    const slugQuery = productNameFromSlug(safe.url);
    if (slugQuery.length >= 3) {
      try {
        const listings = await searchMarket(slugQuery, "broad", safe.market.key, "");
        const prices = listings.map(item => Number(item.price)).filter(price => Number.isFinite(price) && price > 0);
        return {
          marketplace: safe.market.label,
          title: slugQuery,
          url: normalizedUrl,
          price: null,
          currency: "TRY",
          rating: null,
          review_count: null,
          page_verified: false,
          fallback_used: true,
          fallback_query: slugQuery,
          sources: listings,
          marketSummary: marketSummary(prices),
          error: null,
          message: "Ürün sayfasına doğrudan erişilemedi; bağlantıdaki ürün adıyla piyasa ilanları tarandı.",
        };
      } catch (fallbackError) {
        console.error("URL network fallback failed:", fallbackError);
      }
    }
    return {
      error: "product_page_unavailable",
      message: "Ürün sayfasına erişilemedi veya sayfa verisi okunamadı. Fiyat doğrulanamadı.",
      fallback_used: false,
    };
  }
}


Deno.serve(async (req: Request) => {
  try {
    if (req.method === "OPTIONS") return json(200, { status: "ok", message: "CORS preflight accepted" });
    if (req.method !== "POST") return json(405, { status: "error", error: "method_not_allowed", message: "Yalnızca POST istekleri desteklenir." });

    const auth = req.headers.get("Authorization");
    if (!auth?.startsWith("Bearer ")) return json(401, { status: "error", error: "missing_bearer_token", message: "Oturum doğrulaması gerekli." });

    const supabaseUrl = Deno.env.get("SUPABASE_URL");
    const key = Deno.env.get("SUPABASE_ANON_KEY");
    if (!supabaseUrl || !key) return json(503, { status: "error", error: "config_missing", message: "Sunucu yapılandırması eksik." });

    const supabase = createClient(supabaseUrl, key, { global: { headers: { Authorization: auth } } });
    const { data: { user }, error } = await supabase.auth.getUser();
    if (error || !user) return json(401, { status: "error", error: "invalid_token", message: "Oturum geçersiz veya süresi dolmuş." });

    let body: any;
    try {
      body = await req.json();
    } catch {
      return json(400, { status: "error", error: "invalid_json", message: "İstek gövdesi geçerli JSON değil." });
    }
    if (!body || typeof body !== "object" || Array.isArray(body)) {
      return json(400, { status: "error", error: "invalid_payload", message: "İstek gövdesi nesne olmalıdır." });
    }

    const mode = body.mode === "url" ? "url" : "search";
    const matchMode: "strict" | "broad" = body.matchMode === "strict" ? "strict" : "broad";

    if (mode === "url") {
      const rawUrl = String(body.url || "").trim().slice(0, 1000);
      if (!rawUrl) return json(400, { status: "error", mode: "url", error: "missing_url", message: "Analiz edilecek ürün bağlantısı eksik." });

      const analysis = await analyzeUrl(rawUrl, matchMode);
      if (analysis.error) {
        return json(200, {
          mode: "url",
          analysis,
          status: "error",
          error: analysis.error,
          message: analysis.message,
          sources: analysis.sources || [],
          marketSummary: analysis.marketSummary || marketSummary([]),
          metadata: { search_results: (analysis.sources || []).length, verified_product_pages: 0, sample_count: (analysis.marketSummary || marketSummary([])).sampleCount, generated_at: new Date().toISOString() },
        });
      }

      const price = Number(analysis.price) > 0 ? Number(analysis.price) : null;
      const sources = analysis.sources || (price ? [{ ...analysis, page_verified: analysis.page_verified }] : []);
      const summary = analysis.marketSummary || (price ? marketSummary([price]) : marketSummary([]));
      return json(200, {
        mode: "url",
        analysis,
        status: analysis.fallback_used ? "fallback" : "ok",
        message: analysis.message || (analysis.fallback_used ? "Bağlantıdan çıkarılan ürün adıyla piyasa taraması yapıldı." : "Ürün bağlantısı analiz edildi."),
        sources,
        marketSummary: summary,
        metadata: {
          search_results: sources.length,
          verified_product_pages: analysis.page_verified ? 1 : 0,
          sample_count: summary.sampleCount,
          generated_at: new Date().toISOString(),
        },
      });
    }

    const query = String(body.query || "").trim().slice(0, 180);
    const category = String(body.category || "").trim().slice(0, 100);
    const marketplace = String(body.marketplace || "general").trim().toLowerCase();
    if (!query) return json(400, { status: "error", error: "missing_query", message: "Aranacak ürün adı eksik." });
    if (!["trendyol", "hepsiburada", "amazon_tr", "n11", "general"].includes(marketplace)) {
      return json(400, { status: "error", error: "unsupported_marketplace", message: "Desteklenmeyen pazaryeri seçildi." });
    }

    const listings = await searchMarket(query, matchMode, marketplace, category);
    const prices = listings.map(item => Number(item.price)).filter(price => Number.isFinite(price) && price > 0);
    const summary = marketSummary(prices);
    return json(200, {
      mode: "search",
      status: "ok",
      matchMode,
      marketplace,
      query,
      sources: listings,
      marketSummary: summary,
      metadata: {
        search_results: listings.length,
        verified_product_pages: listings.filter(item => item.price).length,
        sample_count: summary.sampleCount,
        confidence: summary.confidence,
      },
    });
  } catch (error) {
    console.error("Unhandled profitlens-product-radar error:", error);
    return json(200, {
      status: "error",
      error: "internal_error",
      message: "Ürün analizi sırasında beklenmeyen bir sunucu hatası oluştu. Lütfen tekrar deneyin.",
    });
  }
});
