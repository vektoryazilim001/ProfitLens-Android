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
  try{
    const url=new URL(raw);
    if(url.protocol!=="https:"||url.username||url.password||url.port)return null;
    const market=markets.find(item=>url.hostname===item.domain||url.hostname.endsWith("."+item.domain));
    if(!market||!isProductUrl(url,market.key))return null;
    return {url,market};
  }catch{return null;}
}
async function analyzeUrl(rawUrl: string) {
  const safe=safeMarketplaceProductUrl(rawUrl);
  if(!safe)return {error:"unsupported_or_invalid_product_url",message:"Yalnızca HTTPS Trendyol, Hepsiburada, Amazon Türkiye ve n11 ürün bağlantıları desteklenir."};
  try{
    const response=await fetch(safe.url.href,{
      headers:{"User-Agent":"Mozilla/5.0 (compatible; ProfitLensResearch/2.0)","Accept":"text/html"},
      redirect:"manual",signal:AbortSignal.timeout(8000)
    });
    if(!response.ok)return {error:"product_page_unavailable",message:"Ürün sayfasına erişilemedi veya yönlendirme engellendi. Fiyat tahmin edilmedi."};
    const html=(await response.text()).slice(0,1_200_000);
    const parsed=parseJsonLdPrice(html);
    return {marketplace:safe.market.label,title:parsed.title||"Ürün sayfası",url:safe.url.href,price:parsed.price,currency:"TRY",rating:parsed.rating,review_count:parsed.reviews,page_verified:Boolean(parsed.title),error:null};
  }catch{
    return {error:"product_page_unavailable",message:"Ürün sayfasına erişilemedi veya sayfa verisi engellendi. Fiyat tahmin edilmedi."};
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
    const u = String(body.url || "").trim().slice(0, 1000);
    if (!u) return json(400, { error: "missing_url" });
    const analysis = await analyzeUrl(u);
    if (analysis.error) return json(422, { mode: "url", analysis, status: "error", error: analysis.error, message: analysis.message });
    const price = Number(analysis.price) > 0 ? Number(analysis.price) : null;
    return json(200, {
      mode: "url", analysis, status: "ok",
      sources: [{ ...analysis, page_verified: analysis.page_verified }],
      marketSummary: price ? marketSummary([price]) : marketSummary([]),
      metadata: { search_results: 1, verified_product_pages: analysis.page_verified ? 1 : 0, sample_count: price ? 1 : 0, generated_at: new Date().toISOString() }
    });
  }

  const query = String(body.query || "").trim().slice(0, 180);
  const category = String(body.category || "").trim().slice(0, 100);
  const marketplace = String(body.marketplace || "general").trim().toLowerCase();
  if (!query) return json(400, { error: "missing_query" });
  if (!["trendyol", "hepsiburada", "amazon_tr", "n11", "general"].includes(marketplace)) return json(400, { error: "unsupported_marketplace" });

  const listings = await searchMarket(query, matchMode, marketplace, category);
  const prices = listings.map(l => Number(l.price)).filter(p => p > 0);
  const summary = marketSummary(prices);

  return json(200, {
    mode: "search",
    matchMode,
    marketplace,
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
