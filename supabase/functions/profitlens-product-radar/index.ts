import { createClient } from "npm:@supabase/supabase-js@2";
 
const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};
 
function json(httpStatus: number, body: unknown) {
  const payload: Record<string, unknown> = body && typeof body === "object" && !Array.isArray(body)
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
 
function marketSummary(prices:number[]) {
  const valid=prices.filter(p=>Number.isFinite(p)&&p>0);if(!valid.length)return {minPrice:null,medianPrice:null,averagePrice:null,maxPrice:null,sampleCount:0,confidence:"low" as const};
  const center=median(valid),clean=valid.filter(p=>p>=center*.35&&p<=center*3);if(!clean.length)return {minPrice:null,medianPrice:null,averagePrice:null,maxPrice:null,sampleCount:0,confidence:"low" as const};
  const avg=clean.reduce((x,y)=>x+y,0)/clean.length;
  return {minPrice:+Math.min(...clean).toFixed(2),medianPrice:+median(clean).toFixed(2),averagePrice:+avg.toFixed(2),maxPrice:+Math.max(...clean).toFixed(2),sampleCount:clean.length,confidence:clean.length>=5?"high" as const:clean.length>=2?"medium" as const:"low" as const};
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
function parseTryPrice(value: string): number | null {
  let raw=value.replace(/\s/g,"").replace(/[₺]/g,"").replace(/TL|TRY/gi,"");
  const m=raw.match(/\d{1,3}(?:[.,]\d{3})*(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?/);
  if(!m)return null; raw=m[0];
  if(raw.includes(",")&&raw.includes("."))raw=raw.lastIndexOf(",")>raw.lastIndexOf(".")?raw.replace(/\./g,"").replace(",","."):raw.replace(/,/g,"");
  else if(raw.includes(","))raw=/,\d{1,2}$/.test(raw)?raw.replace(",","."):raw.replace(/,/g,"");
  else if((raw.match(/\./g)||[]).length>1||/\.\d{3}$/.test(raw))raw=raw.replace(/\./g,"");
  const n=Number(raw);return Number.isFinite(n)&&n>0&&n<100000000?Math.round(n*100)/100:null;
}
function sourceMarket(url:string):string {
  const host=new URL(url).hostname.toLowerCase();
  if(host.includes("trendyol"))return "Trendyol";if(host.includes("hepsiburada"))return "Hepsiburada";
  if(host.includes("amazon"))return "Amazon TR";if(host.includes("n11"))return "n11";
  if(host.includes("pazarama"))return "Pazarama";if(host.includes("akakce"))return "Akakçe";
  if(host.includes("cimri"))return "Cimri";return host.replace(/^www\./,"");
}
function extractWebResults(body:string):Array<{url:string;title:string;snippet:string}> {
  const out:Array<{url:string;title:string;snippet:string}>=[];
  for(const m of body.matchAll(/<item\b[\s\S]*?<title>([\s\S]*?)<\/title>[\s\S]*?<link>([\s\S]*?)<\/link>[\s\S]*?(?:<description>([\s\S]*?)<\/description>)?[\s\S]*?<\/item>/gi)){
    out.push({title:decodeHtml(m[1].replace(/<[^>]+>/g," ").trim()),url:decodeHtml(m[2].trim()),snippet:decodeHtml((m[3]||"").replace(/<[^>]+>/g," ").trim())});
  }
  for(const m of body.matchAll(/<a[^>]+href=["']([^"']+)["'][^>]*>([\s\S]*?)<\/a>/gi)){
    const title=decodeHtml(m[2].replace(/<[^>]+>/g," ").trim());if(title.length<5)continue;
    let url=decodeHtml(m[1]);try{const u=new URL(url,"https://www.google.com");url=u.searchParams.get("uddg")||u.searchParams.get("url")||u.href;}catch{continue;}
    const at=body.indexOf(m[0]);const snippet=decodeHtml(body.slice(at+m[0].length,at+m[0].length+600).replace(/<[^>]+>/g," ").replace(/\s+/g," ").trim());
    out.push({url,title,snippet});
  }
  return out;
}
 
function isCategoryResultUrl(url: URL): boolean {
  const path = url.pathname.toLowerCase();
  // Match category slugs using a plain digit range to avoid escape ambiguity.
  if (/(?:^|\/)(?:kategori|category|categories|collection|collections|c)(?:\/|$)/i.test(path)) return true;
  if (!path || path === "/" || /-x-c[0-9]+/i.test(path)) return true;
  return false;
}
 
function serperPriceEvidence(row: any): string {
  const values = [row?.title, row?.snippet, row?.price, row?.priceRange, row?.price_range];
  const rich = row?.richSnippet ?? row?.rich_snippet ?? row?.richResults;
  if (rich !== undefined) {
    try { values.push(typeof rich === "string" ? rich : JSON.stringify(rich)); } catch { /* ignore non-serializable rich data */ }
  }
  return values.filter(value => value !== null && value !== undefined)
    .map(value => typeof value === "string" ? value : String(value))
    .join(" ");
}
 
function extractTryPrices(value: string): number[] {
  const prices: number[] = [];
  const pattern = /(?:₺\s*|TL\s*|TRY\s*)(\d[\d.\s]*(?:,\d{1,2})?)|(\d[\d.\s]*(?:,\d{1,2})?)\s*(?:₺|TL|TRY)/gi;
  for (const match of value.matchAll(pattern)) {
    const parsed = parseTryPrice(match[1] || match[2] || "");
    if (parsed !== null && parsed >= 1 && parsed <= 100000000) prices.push(parsed);
  }
  return [...new Set(prices)];
}
 
function extractSerperRowPrices(row: any, evidence: string): number[] {
  const prices = extractTryPrices(evidence);
  const currency = String(row?.currency || row?.priceCurrency || row?.price_currency || "").toUpperCase();
  const hasTryCurrency = currency === "TRY" || currency === "TL" || /(?:₺|\bTL\b|\bTRY\b)/i.test(evidence);
  if (hasTryCurrency) {
    const visit = (value: any, key = "") => {
      if (value === null || value === undefined) return;
      if (typeof value === "number" || typeof value === "string") {
        if (!/(price|amount|min|max|low|high)/i.test(key)) return;
        const parsed = parseTryPrice(String(value));
        if (parsed !== null && parsed >= 1 && parsed <= 100000000) prices.push(parsed);
        return;
      }
      if (Array.isArray(value)) { value.forEach(item => visit(item, key)); return; }
      if (typeof value === "object") {
        for (const [childKey, childValue] of Object.entries(value)) visit(childValue, childKey);
      }
    };
    visit(row?.price, "price");
    visit(row?.priceRange, "priceRange");
    visit(row?.price_range, "priceRange");
    visit(row?.richSnippet ?? row?.rich_snippet ?? row?.richResults, "richSnippet");
  }
  return [...new Set(prices)];
}
 
async function serperWebSearch(query: string): Promise<any[]> {
  const key = Deno.env.get("SERPER_API_KEY");
  if (!key) return [];
  const response = await fetch("https://google.serper.dev/search", {
    method: "POST",
    headers: { "X-API-KEY": key, "Content-Type": "application/json" },
    body: JSON.stringify({ q: query, gl: "tr", hl: "tr", num: 15 }),
    signal: AbortSignal.timeout(12000),
  });
  if (!response.ok) throw new Error("Serper web HTTP " + response.status);
  const data = await response.json();
  return (Array.isArray(data.organic) ? data.organic : []).flatMap((row: any) => {
    try {
      const url = new URL(String(row.link || ""));
      if (url.protocol !== "https:" || isCategoryResultUrl(url)) return [];
      const evidence = serperPriceEvidence(row);
      const prices = extractTryPrices(evidence);
      if (!prices.length) return [];
      const title = String(row.title || query).slice(0, 240);
      return [{
        marketplace: sourceMarket(url.href), title, url: url.href,
        price: Math.min(...prices), price_hint: Math.min(...prices), priceRange: prices.length > 1 ? { min: Math.min(...prices), max: Math.max(...prices) } : null,
        currency: "TRY", rating: Number(row.rating) || null, review_count: Number(row.ratingCount) || null,
        source_type: "serper_web_price", price_evidence: evidence.slice(0, 480),
      }];
    } catch { return []; }
  });
}
 
async function serperShopping(query:string):Promise<any[]> {
  const key=Deno.env.get("SERPER_API_KEY");if(!key)return [];
  const r=await fetch("https://google.serper.dev/shopping",{method:"POST",headers:{"X-API-KEY":key,"Content-Type":"application/json"},body:JSON.stringify({q:query,gl:"tr",hl:"tr",num:20}),signal:AbortSignal.timeout(12000)});
  if(!r.ok)throw new Error("Serper HTTP "+r.status);
  const data=await r.json();return (Array.isArray(data.shopping)?data.shopping:[]).flatMap((x:any)=>{
    try{const url=new URL(String(x.link||x.productLink||""));if(url.protocol!=="https:")return [];
      const price=Number(x.extractedPrice)>0?Number(x.extractedPrice):parseTryPrice(String(x.price||""));
      return [{sellerName:String(x.source||sourceMarket(url.href)),marketplace:sourceMarket(url.href),title:String(x.title||query).slice(0,240),url:url.href,price,currency:"TRY",rating:Number(x.rating)||null,review_count:Number(x.ratingCount)||null,source_type:"google_shopping"}];
    }catch{return [];}
  });
}
async function searchMarket(query:string,mode:"strict"|"broad",marketplace:string,category:string) {
  const q=[query,category].filter(Boolean).join(" ").trim(),variants=queryVariants(q),all=new Map<string,any>();
  if(Deno.env.get("SERPER_API_KEY")){
    const shoppingResults=await Promise.allSettled(variants.map(v=>serperShopping(v)));
    let shoppingCount=0;
    for(const result of shoppingResults)if(result.status==="fulfilled")for(const item of result.value){
      if(marketplace!=="general"&&!fold(item.marketplace).includes(fold(markets.find(x=>x.key===marketplace)?.label||marketplace)))continue;
      if(item.price&&overlap(item.title,query)<0.35)continue;
      shoppingCount++;
      const existing=all.get(item.url);
      all.set(item.url,{...existing,...item,price:Number(item.price)>0?item.price:(Number(existing?.price)>0?existing.price:null),sellerName:item.sellerName||existing?.sellerName});
    }
 
    // Google Shopping may return no Turkish listings. In that case, use three
    // independent, price-focused Google Web Search queries in parallel.
    if(shoppingCount===0){
      const fallbackQueries=[
        `"${query}" "TL" fiyatları`,
        `"${query}" site:trendyol.com OR site:hepsiburada.com OR site:amazon.com.tr`,
        `"${query}" en ucuz fiyat akakce cimri`,
      ];
      const webResults=await Promise.allSettled(fallbackQueries.map(searchQuery=>serperWebSearch(searchQuery)));
      for(const result of webResults)if(result.status==="fulfilled")for(const item of result.value){
        if(!Number(item.price)||Number(item.price)<=0)continue;
        if(marketplace!=="general"&&!fold(item.marketplace).includes(fold(markets.find(x=>x.key===marketplace)?.label||marketplace)))continue;
        if(overlap(item.title+" "+item.price_evidence,query)<(mode==="strict"?0.7:0.35))continue;
        const existing=all.get(item.url);
        all.set(item.url,{...existing,...item,price:Number(item.price),sellerName:item.sellerName||existing?.sellerName});
      }
    }
  }
  if(all.size<5){
    const jobs=variants.flatMap(v=>{const term=encodeURIComponent(v+" fiyat TL Türkiye");return [
      fetchText("https://www.google.com/search?output=rss&q="+term).then(extractWebResults),
      fetchText("https://www.bing.com/search?format=rss&q="+term).then(extractWebResults),
      fetchText("https://html.duckduckgo.com/html/?q="+term).then(extractWebResults),
      fetchText("https://search.yahoo.com/search?p="+term).then(extractWebResults),
      fetchText("https://www.google.com/search?output=rss&q="+encodeURIComponent("site:akakce.com "+v)).then(extractWebResults),
      fetchText("https://www.google.com/search?output=rss&q="+encodeURIComponent("site:cimri.com "+v)).then(extractWebResults),
      fetchText("https://www.bing.com/search?format=rss&q="+encodeURIComponent("site:epey.com "+v)).then(extractWebResults)
    ];});
    const results=await Promise.allSettled(jobs);
    for(const result of results)if(result.status==="fulfilled")for(const row of result.value){
      try{const url=new URL(row.url);if(url.protocol!=="https:"||!url.hostname.includes("."))continue;
        const evidence=row.title+" "+row.snippet+" "+url.hostname;
        if(overlap(evidence,query)<(mode==="strict"?0.7:0.35))continue;
        const found=[...(row.title+" "+row.snippet).matchAll(/(?:₺\s*|TL\s*|TRY\s*)(\d[\d.,\s]{1,15})|(\d[\d.,\s]{1,15})\s*(?:₺|TL|TRY)/gi)];
        let price:number|null=null;for(const m of found){const p=parseTryPrice(m[1]||m[2]||"");if(p&&(!price||p<price))price=p;}
        if(marketplace!=="general"){const target=markets.find(x=>x.key===marketplace);if(target&&!url.hostname.endsWith(target.domain))continue;}
        const existing=all.get(url.href);all.set(url.href,{...existing,marketplace:sourceMarket(url.href),title:row.title.slice(0,240)||query,url:url.href,price:Number(existing?.price)>0?existing.price:null,price_hint:price,currency:"TRY",rating:existing?.rating??null,review_count:existing?.review_count??null,availability:null,source_type:existing?.source_type||"search_snippet",sellerName:existing?.sellerName,price_evidence:existing?.price_evidence||(price?(row.title+" "+row.snippet).slice(0,320):null)});
      }catch{/* invalid result */}
    }
  }
  const queryIntent = classifyQueryIntent(query, false);
  const categoryTokens = tokens(query);
  const genericCategory = queryIntent === "category" && categoryTokens.length <= 2;
  const filtered = [...all.values()].filter(item => {
    try {
      if (isCategoryResultUrl(new URL(String(item.url || "")))) return false;
    } catch { return false; }
    if (!genericCategory) return true;
    return !/\b(kablo|adapt[oö]r|yedek par[cç]a|kılıf|koruyucu|stand|tutucu|vida|tamir|onarım|replacement|case|cover|charger)\b/i.test(String(item.title || ""));
  });
  return filtered.sort((x,y)=>(x.price||Number.MAX_SAFE_INTEGER)-(y.price||Number.MAX_SAFE_INTEGER)).slice(0,30);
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
 
async function analyzeUrl(rawUrl: string): Promise<any> {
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
          const listings = await searchMarket(slugQuery, "broad", "general", "");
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
        const listings = await searchMarket(slugQuery, "broad", "general", "");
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
 
 
 
function buildProfitDecision(input:any,summary:any) {
 const cost=Math.max(0,Number(input.unit_cost)||0),extras=Math.max(0,Number(input.other_costs)||0);
 const pct=(v:any)=>Math.max(0,Number(v)||0)/100;
 const commission=pct(input.commission_rate),vat=pct(input.vat_rate),tax=pct(input.tax_rate),withholding=pct(input.withholding_rate??1),margin=pct(input.target_margin??20);
 const vatFactor=1+vat,vatIncluded=input.vat_mode==="included",netCoefficient=vatIncluded?1/vatFactor:1,grossCoefficient=vatIncluded?1:vatFactor;
 const hasCost=Number(input.unit_cost)>0, fixed=cost+extras,base=netCoefficient-commission*grossCoefficient-tax*netCoefficient-withholding*grossCoefficient,target=base-margin*netCoefficient;
 const breakEven=hasCost&&base>0?fixed/base:null,targetPrice=hasCost&&target>0?fixed/target:null,market=Number(summary?.medianPrice)>0?Number(summary.medianPrice):null;
 let verdict="insufficient_data",message="Piyasa medyanı veya maliyet verisi olmadan güvenilir karar üretilemez.";
 if(breakEven!==null&&targetPrice!==null&&market!==null){
  if(market>targetPrice){verdict="profitable";message="Piyasa medyanı ("+market.toFixed(2)+" ₺), hedef fiyatınızın ("+targetPrice.toFixed(2)+" ₺) üzerinde. Hedef marjla rekabet alanı var.";}
  else if(market>breakEven){verdict="low_margin";message="Piyasa fiyatı başabaş noktasının ("+breakEven.toFixed(2)+" ₺) üzerinde; hedef marjınızın altında.";}
  else{verdict="loss_risk";message="Piyasa medyanı başabaş sınırınızın ("+breakEven.toFixed(2)+" ₺) altında. Maliyeti düşürmeden bu fiyatta satış zarar riski taşır.";}
 }
 const round=(n:number|null)=>n===null?null:+n.toFixed(2);
 return {verdict,message,currency:"TRY",unitCost:cost,extraCosts:extras,commissionRate:commission,vatRate:vat,vatMode:vatIncluded?"included":"excluded",taxRate:tax,withholdingRate:withholding,targetMargin:margin,fixedCost:fixed,breakEvenPrice:round(breakEven),targetPrice:round(targetPrice),marketMedian:market,estimatedNetProfitAtMedian:market!==null&&hasCost?round(market*base-fixed):null,formulaNote:"Planlama modeli: KDV dahil/hariç fiyat dönüşümü, komisyon ve stopaj hesaplanır; ek vergi payı kullanıcı varsayımıdır. Alış ve ek giderler KDV hariç girilmelidir; indirilecek alış KDV’si, gelir/kurumlar vergisi matrahı ve muhasebe mahsuplaşmaları fatura/vergi statüsü olmadan hesaplanamaz."};
}
 
 
function normalizeRate(value: unknown, fallback = 0): number {
  const n = Number(value);
  if (!Number.isFinite(n) || n < 0) return fallback / 100;
  return n / 100;
}
function estimateProfitAtPrice(price: number, input: any): number | null {
  const cost = Number(input.unit_cost);
  if (!Number.isFinite(cost) || cost <= 0 || !Number.isFinite(price) || price <= 0) return null;
  const extras = Math.max(0, Number(input.other_costs) || 0);
  const commission = normalizeRate(input.commission_rate);
  const vat = normalizeRate(input.vat_rate);
  const tax = normalizeRate(input.tax_rate);
  const withholding = normalizeRate(input.withholding_rate, 1);
  const vatFactor = 1 + vat;
  const vatIncluded = input.vat_mode === "included";
  const netCoefficient = vatIncluded ? 1 / vatFactor : 1;
  const grossCoefficient = vatIncluded ? 1 : vatFactor;
  const retained = netCoefficient - commission * grossCoefficient - tax * netCoefficient - withholding * grossCoefficient;
  return Number((price * retained - cost - extras).toFixed(2));
}
function classifyQueryIntent(query: string, isUrl = false): "category" | "branded_product" | "url" {
  if (isUrl) return "url";
  const words = query.trim().split(/\s+/).filter(Boolean);
  const brandLike = /\d|\b(?:pro|max|ultra|gaming|rgb|core|ryzen|geforce|rtx|gtx|iphone|galaxy|corsair|logitech|samsung|apple|asus|lenovo|hp|dell|xiaomi|razer)\b/i.test(query);
  return words.length > 1 || brandLike ? "branded_product" : "category";
}
function buildSegments(listings: any[], intent: string) {
  if (intent !== "category") return [];
  const priced = listings.filter(x => Number(x.price) > 0).sort((a,b) => a.price-b.price);
  if (!priced.length) return [];
  const clean = priced.filter(x => !/\b(kablo|adapt[oö]r|yedek par[cç]a|kılıf|koruyucu|stand|tutucu|fan|soğutucu|vida|tamir|onarım|replacement|case|cover|charger)\b/i.test(x.title || ""));
  const source = clean.length ? clean : priced;
  const at = (p: number) => source[Math.min(source.length - 1, Math.floor((source.length - 1) * p))].price;
  const brands = new Map<string, number>();
  for (const item of source) {
    const brand = String(item.title || "").match(/\b(Apple|Samsung|Xiaomi|Corsair|Logitech|Razer|Asus|MSI|Kingston|Crucial|Lenovo|HP|Dell|JBL|Sony|Philips|Bosch|Nike|Adidas|Puma)\b/i)?.[1];
    if (brand) brands.set(brand, (brands.get(brand) || 0) + 1);
  }
  return [
    { key: "economy", label: "Ekonomik Segment", minPrice: at(0), maxPrice: at(0.33), sampleCount: Math.max(1, Math.ceil(source.length / 3)) },
    { key: "mid", label: "Orta Segment (Ana Pazar)", minPrice: at(0.33), maxPrice: at(0.75), sampleCount: Math.max(1, Math.ceil(source.length / 2)) },
    { key: "premium", label: "Premium / Marka Segmenti", minPrice: at(0.75), maxPrice: at(1), sampleCount: Math.max(1, Math.ceil(source.length / 4)) },
  ].map(segment => ({ ...segment, minPrice: Number(segment.minPrice.toFixed(2)), maxPrice: Number(segment.maxPrice.toFixed(2)) }));
}
function buildMarketSignals(listings: any[]) {
  const sellers = new Set<string>();
  let reviews = 0, rated = 0, ratingTotal = 0;
  for (const item of listings) {
    try { sellers.add(String(item.sellerName || new URL(item.url).hostname.replace(/^www\./, ""))); } catch { /* ignore invalid source */ }
    const count = Number(item.review_count);
    if (Number.isFinite(count) && count > 0) reviews += count;
    const rating = Number(item.rating);
    if (Number.isFinite(rating) && rating > 0 && rating <= 5) { ratingTotal += rating; rated++; }
  }
  const sellerSourceCount = sellers.size;
  const sellerCount = sellerSourceCount;
  const demand = reviews >= 1000 || (reviews >= 250 && rated >= 8) ? "Yüksek Talep"
    : reviews >= 100 || rated >= 3 ? "Orta Talep" : "Düşük Talep";
  const competition = sellerCount >= 15 ? "Yoğun Rekabet"
    : sellerCount >= 5 ? "Orta Rekabet" : "Düşük Rekabet (Fırsat)";
  return { demand, competition, sellerCount, sellerSourceCount, sellerIdentityType: "provider source label or domain; verified merchant account count is unavailable", observedReviewCount: reviews, ratedListingCount: rated,
    averageRating: rated ? Number((ratingTotal / rated).toFixed(2)) : null,
    basis: "Yorum ve puanlar talep sinyali; farklı kaynak etiketi/alan adı rekabet göstergesidir, doğrulanmış satıcı hesabı veya aylık satış adedi değildir." };
}
function enrichRadarPayload(query: string, listings: any[], input: any, summary: any, isUrl = false) {
  const queryIntent = classifyQueryIntent(query, isUrl);
  const enrichedListings = listings.map(item => ({ ...item,
    estimatedNetProfit: Number(item.price) > 0 ? estimateProfitAtPrice(Number(item.price), input) : null }));
  const brands = new Map<string, number>();
  for (const item of listings) {
    const brand = String(item.title || "").match(/\b(Apple|Samsung|Xiaomi|Corsair|Logitech|Razer|Asus|MSI|Kingston|Crucial|Lenovo|HP|Dell|JBL|Sony|Philips|Bosch|Nike|Adidas|Puma)\b/i)?.[1];
    if (brand) brands.set(brand, (brands.get(brand) || 0) + 1);
  }
  const topBrands = [...brands.entries()].sort((a,b)=>b[1]-a[1]).slice(0,8).map(([name,count])=>({name,count}));
  const baseQuery = query.trim();
  const refinedQueries = [...new Set([baseQuery, ...topBrands.slice(0,5).map(x=>baseQuery+" "+x.name)])].filter(Boolean);
  const marketSignals = buildMarketSignals(listings);
  const profitDecision = buildProfitDecision(input, summary);
  return { queryIntent, segments: buildSegments(listings, queryIntent), topBrands, refinedQueries,
    marketSignals, profitDecision, listings: enrichedListings };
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
 
      const analysis = await analyzeUrl(rawUrl);
      if (analysis.error) {
        const analysisSources: any[] = Array.isArray(analysis.sources) ? analysis.sources : [];
        return json(200, {
          mode: "url",
          analysis,
          status: "error",
          error: analysis.error,
          message: analysis.message,
          sources: analysisSources,
          marketSummary: analysis.marketSummary || marketSummary([]),
          ...enrichRadarPayload(analysis.title || rawUrl, analysisSources, body, analysis.marketSummary || marketSummary([]), true),
          metadata: { search_results: analysisSources.length, priced_listings: analysisSources.filter((item: any) => Number(item.price) > 0).length, sample_count: (analysis.marketSummary || marketSummary([])).sampleCount, generated_at: new Date().toISOString() },
        });
      }
 
      const price = Number(analysis.price) > 0 ? Number(analysis.price) : null;
      const sources: any[] = Array.isArray(analysis.sources) ? analysis.sources : (price ? [{ ...analysis, page_verified: analysis.page_verified }] : []);
      const summary = analysis.marketSummary || (price ? marketSummary([price]) : marketSummary([]));
      return json(200, {
        mode: "url",
        analysis,
        status: analysis.fallback_used ? "fallback" : "ok",
        message: analysis.message || (analysis.fallback_used ? "Bağlantıdan çıkarılan ürün adıyla piyasa taraması yapıldı." : "Ürün bağlantısı analiz edildi."),
        sources,
        marketSummary: summary,
        ...enrichRadarPayload(analysis.title || rawUrl, sources, body, summary, true),
        metadata: {
          search_results: sources.length,
          priced_listings: sources.filter((item: any) => item.price && item.source_type === "google_shopping").length,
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
      ...enrichRadarPayload(query, listings, body, summary, false),
      metadata: {
        search_results: listings.length,
        priced_listings: listings.filter(item => Number(item.price) > 0).length,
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
 