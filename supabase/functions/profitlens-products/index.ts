import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, DELETE, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

const allowedHosts = [
  "trendyol.com", "hepsiburada.com", "amazon.com.tr", "amazon.com",
  "n11.com", "pazarama.com", "ciceksepeti.com", "idefix.com",
];

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), { status, headers: cors });
}

function marketplaceFor(host: string): string | null {
  return allowedHosts.find((domain) => host === domain || host.endsWith("." + domain)) ?? null;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (!["GET", "POST", "DELETE"].includes(req.method)) return json(405, { error: "method_not_allowed" });

  const url = new URL(req.url);
  const authHeader = req.headers.get("Authorization");
  if (!authHeader?.startsWith("Bearer ")) return json(401, { error: "missing_bearer_token" });

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  if (!supabaseUrl || !anonKey) return json(500, { error: "server_configuration_missing" });

  const supabase = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authHeader } },
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const { data: userData, error: userError } = await supabase.auth.getUser();
  if (userError || !userData.user) return json(401, { error: "invalid_session" });
  const userId = userData.user.id;

  if (req.method === "GET") {
    const { data, error } = await supabase.from("tracked_products")
      .select("id,marketplace,product_url,title,image_url,current_price,currency,in_stock,is_active,scan_interval_hours,last_scanned_at,next_scan_at,created_at")
      .eq("user_id", userId).order("created_at", { ascending: false }).limit(200);
    if (error) return json(400, { error: "products_read_failed", detail: error.message });
    return json(200, { products: data ?? [] });
  }

  if (req.method === "DELETE") {
    const id = url.searchParams.get("id");
    if (!id || !/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(id)) {
      return json(400, { error: "valid_product_id_required" });
    }
    const { error } = await supabase.from("tracked_products").delete().eq("id", id).eq("user_id", userId);
    if (error) return json(400, { error: "product_delete_failed", detail: error.message });
    return json(200, { deleted: true });
  }

  let body: Record<string, unknown>;
  try {
    const raw = await req.text();
    if (raw.length > 16000) return json(413, { error: "payload_too_large" });
    body = JSON.parse(raw);
  } catch {
    return json(400, { error: "invalid_json" });
  }

  if (typeof body.product_url !== "string" || body.product_url.length > 2048) {
    return json(400, { error: "product_url_required" });
  }

  let productUrl: URL;
  try { productUrl = new URL(body.product_url); } catch { return json(400, { error: "invalid_product_url" }); }
  if (productUrl.protocol !== "https:" || productUrl.username || productUrl.password) {
    return json(400, { error: "https_product_url_required" });
  }
  const marketplace = marketplaceFor(productUrl.hostname.toLowerCase());
  if (!marketplace) return json(422, { error: "unsupported_marketplace" });

  const interval = body.scan_interval_hours === undefined ? 24 : Number(body.scan_interval_hours);
  if (!Number.isInteger(interval) || interval < 1 || interval > 168) {
    return json(400, { error: "scan_interval_hours_must_be_1_to_168" });
  }
  const currency = body.currency === undefined ? "TRY" : String(body.currency);
  if (!["TRY", "USD", "EUR", "GBP"].includes(currency)) return json(400, { error: "unsupported_currency" });

  const { data, error } = await supabase.from("tracked_products").insert({
    user_id: userId,
    marketplace,
    product_url: productUrl.toString(),
    title: typeof body.title === "string" ? body.title.slice(0, 500) : null,
    currency,
    scan_interval_hours: interval,
    next_scan_at: new Date().toISOString(),
  }).select("id,marketplace,product_url,title,currency,is_active,scan_interval_hours,next_scan_at,created_at").single();

  if (error) {
    if (error.code === "23505") return json(409, { error: "product_already_tracked" });
    return json(400, { error: "product_create_failed", detail: error.message });
  }
  return json(201, { product: data });
});
