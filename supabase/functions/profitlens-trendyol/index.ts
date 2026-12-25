import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, DELETE, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};
function json(status: number, body: unknown) { return new Response(JSON.stringify(body), { status, headers: cors }); }
function encode64(bytes: Uint8Array): string {
  let binary = ""; for (const byte of bytes) binary += String.fromCharCode(byte); return btoa(binary);
}
function decode64(value: string): Uint8Array {
  const binary = atob(value); return Uint8Array.from(binary, (c) => c.charCodeAt(0));
}
function arrayBuffer(bytes: Uint8Array): ArrayBuffer {
  const buffer = new ArrayBuffer(bytes.byteLength);
  new Uint8Array(buffer).set(bytes);
  return buffer;
}
async function encryptionKey() {
  const encoded = Deno.env.get("TRENDYOL_CREDENTIALS_ENCRYPTION_KEY");
  if (!encoded) throw new Error("credential_encryption_not_configured");
  const raw = decode64(encoded);
  if (raw.length !== 32) throw new Error("credential_encryption_key_must_be_32_bytes");
  return await crypto.subtle.importKey("raw", arrayBuffer(raw), "AES-GCM", false, ["encrypt", "decrypt"]);
}
async function encryptCredentials(value: string) {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const cipher = await crypto.subtle.encrypt({ name: "AES-GCM", iv: arrayBuffer(iv) }, await encryptionKey(), arrayBuffer(new TextEncoder().encode(value)));
  return { encrypted: encode64(new Uint8Array(cipher)), iv: encode64(iv) };
}
async function decryptCredentials(encrypted: string, iv: string) {
  const plain = await crypto.subtle.decrypt({ name: "AES-GCM", iv: arrayBuffer(decode64(iv)) }, await encryptionKey(), arrayBuffer(decode64(encrypted)));
  return JSON.parse(new TextDecoder().decode(plain)) as { api_key: string; api_secret: string };
}
async function delay(ms: number) { await new Promise((resolve) => setTimeout(resolve, ms)); }

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (!["GET", "POST", "DELETE"].includes(req.method)) return json(405, { error: "method_not_allowed" });
  const authHeader = req.headers.get("Authorization");
  if (!authHeader?.startsWith("Bearer ")) return json(401, { error: "missing_bearer_token" });
  const url = Deno.env.get("SUPABASE_URL"), anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !anonKey || !serviceKey) return json(503, { error: "server_configuration_missing" });
  const auth = createClient(url, anonKey, { global: { headers: { Authorization: authHeader } },
    auth: { persistSession: false, autoRefreshToken: false } });
  const { data: userData, error: authError } = await auth.auth.getUser();
  if (authError || !userData.user) return json(401, { error: "invalid_session" });
  const userId = userData.user.id;
  const service = createClient(url, serviceKey, { auth: { persistSession: false, autoRefreshToken: false } });
  const params = new URL(req.url).searchParams;
  const action = params.get("action") || "connection";

  if (action === "connection" && req.method === "GET") {
    const { data, error } = await service.from("marketplace_connections").select("supplier_id,updated_at")
      .eq("user_id", userId).eq("marketplace", "trendyol").maybeSingle();
    if (error) return json(500, { error: "connection_lookup_failed" });
    return json(200, { connected: !!data, supplier_id: data?.supplier_id ?? null, updated_at: data?.updated_at ?? null });
  }
  if (action === "connection" && req.method === "DELETE") {
    const { error } = await service.from("marketplace_connections").delete().eq("user_id", userId).eq("marketplace", "trendyol");
    if (error) return json(500, { error: "connection_delete_failed" });
    return json(200, { disconnected: true });
  }
  if (action === "connection" && req.method === "POST") {
    let body: Record<string, unknown>;
    try { const raw = await req.text(); if (raw.length > 12000) return json(413, { error: "payload_too_large" }); body = JSON.parse(raw); }
    catch { return json(400, { error: "invalid_json" }); }
    const supplierId = typeof body.supplier_id === "string" ? body.supplier_id.trim() : "";
    const apiKey = typeof body.api_key === "string" ? body.api_key.trim() : "";
    const apiSecret = typeof body.api_secret === "string" ? body.api_secret.trim() : "";
    if (!/^\d{1,20}$/.test(supplierId) || apiKey.length < 8 || apiKey.length > 512 || apiSecret.length < 8 || apiSecret.length > 512) {
      return json(400, { error: "valid_supplier_id_and_api_credentials_required" });
    }
    let encrypted: { encrypted: string; iv: string };
    try { encrypted = await encryptCredentials(JSON.stringify({ api_key: apiKey, api_secret: apiSecret })); }
    catch { return json(503, { error: "credential_encryption_not_configured" }); }
    const { error } = await service.from("marketplace_connections").upsert({
      user_id: userId, marketplace: "trendyol", supplier_id: supplierId,
      encrypted_credentials: encrypted.encrypted, encryption_iv: encrypted.iv, updated_at: new Date().toISOString(),
    }, { onConflict: "user_id,marketplace" });
    if (error) return json(500, { error: "connection_save_failed" });
    return json(200, { connected: true, supplier_id: supplierId });
  }

  if (action === "products" && req.method === "GET") {
    const { data: connection, error: connectionError } = await service.from("marketplace_connections")
      .select("supplier_id,encrypted_credentials,encryption_iv")
      .eq("user_id", userId).eq("marketplace", "trendyol").maybeSingle();
    if (connectionError) return json(500, { error: "connection_lookup_failed" });
    if (!connection) return json(409, { error: "trendyol_not_connected" });
    let credentials;
    try { credentials = await decryptCredentials(connection.encrypted_credentials, connection.encryption_iv); }
    catch { return json(503, { error: "credential_decryption_failed" }); }
    const basic = btoa(credentials.api_key + ":" + credentials.api_secret);
    const products: Array<Record<string, unknown>> = [];
    let contentCount = 0, totalElements = 0;
    for (let page = 0; page < 10; page++) {
      const query = new URLSearchParams({ size: "100", page: String(page) });
      const endpoint = "https://apigw.trendyol.com/integration/product/sellers/" +
        encodeURIComponent(connection.supplier_id) + "/products/approved?" + query.toString();
      const response = await fetch(endpoint, {
        headers: { "Authorization": "Basic " + basic,
          "User-Agent": connection.supplier_id + " - SelfIntegration", "Accept": "application/json" },
        signal: AbortSignal.timeout(20000),
      });
      if (!response.ok) return json(response.status === 401 || response.status === 403 ? 502 : response.status,
        { error: response.status === 429 ? "trendyol_rate_limited" : "trendyol_products_request_failed", upstream_status: response.status });
      let data: Record<string, unknown>;
      try { data = await response.json(); } catch { return json(502, { error: "trendyol_invalid_response" }); }
      const content = Array.isArray(data.content) ? data.content as Array<Record<string, unknown>> : [];
      contentCount += content.length;
      totalElements = Number(data.totalElements || totalElements || content.length);
      for (const item of content) {
        const variants = Array.isArray(item.variants) ? item.variants as Array<Record<string, unknown>> : [];
        for (const variant of variants) {
          const price = variant.price && typeof variant.price === "object" ? variant.price as Record<string, unknown> : {};
          const stock = variant.stock && typeof variant.stock === "object" ? variant.stock as Record<string, unknown> : {};
          products.push({
            barcode: variant.barcode ?? null, title: item.title ?? "Trendyol ürünü",
            product_url: variant.productUrl ?? null, content_id: item.contentId ?? null,
            sale_price: price.salePrice ?? null, list_price: price.listPrice ?? null,
            customer_price: price.priceSeenByCustomer ?? null,
            stock_quantity: stock.quantity ?? null, commission: variant.commission ?? null,
            stock_code: variant.stockCode ?? null, on_sale: variant.onSale ?? null, currency: "TRY",
          });
        }
      }
      if (content.length < 100) break;
      await delay(220);
    }
    return json(200, { count: products.length, content_count: contentCount,
      total_elements: totalElements, truncated: totalElements > contentCount, products });
  }

  if (action !== "orders" || req.method !== "GET") return json(400, { error: "unsupported_action" });
  const startDate = Number(params.get("startDate")), endDate = Number(params.get("endDate")), now = Date.now();
  const maxWindow = 14 * 24 * 60 * 60 * 1000;
  if (!Number.isFinite(startDate) || !Number.isFinite(endDate) || startDate <= 0 || endDate <= startDate ||
      endDate > now + 60_000 || endDate - startDate > maxWindow) return json(400, { error: "date_range_must_be_within_14_days" });
  const { data: connection, error: connectionError } = await service.from("marketplace_connections")
    .select("supplier_id,encrypted_credentials,encryption_iv").eq("user_id", userId).eq("marketplace", "trendyol").maybeSingle();
  if (connectionError) return json(500, { error: "connection_lookup_failed" });
  if (!connection) return json(409, { error: "trendyol_not_connected" });
  let credentials: { api_key: string; api_secret: string };
  try { credentials = await decryptCredentials(connection.encrypted_credentials, connection.encryption_iv); }
  catch { return json(503, { error: "credential_decryption_failed" }); }

  const basic = btoa(credentials.api_key + ":" + credentials.api_secret);
  const orders: Array<Record<string, unknown>> = [];
  let totalElements = 0, totalPages = 0, truncated = false;
  for (let page = 0; page < 50; page++) {
    const query = new URLSearchParams({ startDate: String(startDate), endDate: String(endDate),
      orderByField: "PackageLastModifiedDate", orderByDirection: "DESC", size: "200", page: String(page) });
    const endpoint = "https://apigw.trendyol.com/integration/order/sellers/" + encodeURIComponent(connection.supplier_id) + "/v2/orders?" + query.toString();
    let response: Response | null = null;
    for (let attempt = 0; attempt < 2; attempt++) {
      response = await fetch(endpoint, { headers: { "Authorization": "Basic " + basic,
        "User-Agent": connection.supplier_id + " - SelfIntegration", "Accept": "application/json" },
        signal: AbortSignal.timeout(20000) });
      if (response.status !== 429 || attempt === 1) break;
      const retryAfter = Math.min(3000, Math.max(500, Number(response.headers.get("Retry-After") || 1) * 1000));
      await delay(retryAfter);
    }
    if (!response) return json(502, { error: "trendyol_no_response" });
    if (!response.ok) return json(response.status === 401 || response.status === 403 ? 502 : response.status,
      { error: response.status === 429 ? "trendyol_rate_limited" : "trendyol_api_request_failed", upstream_status: response.status });
    let data: Record<string, unknown>;
    try { data = await response.json(); } catch { return json(502, { error: "trendyol_invalid_response" }); }
    const content = Array.isArray(data.content) ? data.content as Array<Record<string, unknown>> : [];
    totalElements = Number(data.totalElements || totalElements || content.length);
    totalPages = Number(data.totalPages || totalPages || 1);
    for (const item of content) {
      const lines = Array.isArray(item.lines) ? item.lines as Array<Record<string, unknown>> : [];
      orders.push({ shipment_package_id: item.shipmentPackageId ?? null, order_number: item.orderNumber ?? null,
        status: item.status ?? null, order_date: item.orderDate ?? null, last_modified: item.lastModifiedDate ?? item.packageLastModifiedDate ?? null,
        total_price: item.packageTotalPrice ?? item.totalPrice ?? null, currency: item.currencyCode ?? "TRY", line_count: lines.length,
        items: lines.slice(0, 50).map((line) => ({ product_name: typeof line.productName === "string" ? line.productName.slice(0, 180) : null,
          barcode: typeof line.barcode === "string" ? line.barcode.slice(0, 80) : null, quantity: Number(line.quantity || 0), price: line.lineUnitPrice ?? line.lineGrossAmount ?? null })) });
    }
    if (content.length === 0 || page + 1 >= totalPages) break;
    if (page === 49) truncated = totalElements > orders.length;
    await delay(220);
  }
  return json(200, { supplier_id: connection.supplier_id, count: orders.length, total_elements: totalElements,
    truncated: truncated || totalElements > orders.length, max_records: 10000, orders });
});
