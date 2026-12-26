import { createClient } from "npm:@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "paddle-signature, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8"
};

function json(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

function hex(bytes: Uint8Array): string {
  return [...bytes].map(value => value.toString(16).padStart(2, "0")).join("");
}

function constantTimeEqual(left: string, right: string): boolean {
  if (left.length !== right.length) return false;
  let difference = 0;
  for (let index = 0; index < left.length; index++) {
    difference |= left.charCodeAt(index) ^ right.charCodeAt(index);
  }
  return difference === 0;
}

async function verifySignature(rawBody: string, header: string, secret: string): Promise<boolean> {
  const values = new Map<string, string[]>();
  for (const part of header.split(";")) {
    const [key, value] = part.trim().split("=", 2);
    if (!key || !value) continue;
    values.set(key, [...(values.get(key) || []), value]);
  }
  const timestamp = values.get("ts")?.[0];
  const signatures = values.get("h1") || [];
  if (!timestamp || !/^\d+$/.test(timestamp) || signatures.length === 0) return false;
  const timestampNumber = Number(timestamp);
  if (!Number.isFinite(timestampNumber) || Math.abs(Date.now() / 1000 - timestampNumber) > 300) return false;

  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const signed = new TextEncoder().encode(timestamp + ":" + rawBody);
  const expected = hex(new Uint8Array(await crypto.subtle.sign("HMAC", key, signed)));
  return signatures.some(signature => constantTimeEqual(expected, signature));
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: corsHeaders });
  if (request.method !== "POST") return json(405, { error: "method_not_allowed" });

  const secret = Deno.env.get("PADDLE_WEBHOOK_SECRET");
  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!secret || !supabaseUrl || !serviceRoleKey) return json(503, { error: "paddle_webhook_not_configured" });

  const signature = request.headers.get("Paddle-Signature") || "";
  const rawBody = await request.text();
  if (!await verifySignature(rawBody, signature, secret)) return json(401, { error: "invalid_paddle_signature" });

  let event: Record<string, unknown>;
  try {
    event = JSON.parse(rawBody);
  } catch {
    return json(400, { error: "invalid_event_payload" });
  }
  const eventType = String(event.event_type || "");
  if (!["subscription.created", "subscription.updated", "subscription.canceled", "subscription.trialing", "subscription.activated", "subscription.past_due", "subscription.paused"].includes(eventType)) {
    return json(200, { received: true, ignored: true });
  }

  const data = event.data as Record<string, any> | undefined;
  if (!data?.id) return json(400, { error: "subscription_id_missing" });
  const admin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false }
  });

  let userId = typeof data.custom_data?.supabase_user_id === "string" ? data.custom_data.supabase_user_id : "";
  if (!userId) {
    const { data: existing } = await admin
      .from("subscriptions")
      .select("user_id")
      .eq("provider_subscription_id", data.id)
      .maybeSingle();
    userId = existing?.user_id || "";
  }
  if (!userId) return json(500, { error: "subscription_user_binding_missing" });

  const { data: authUser } = await admin.auth.admin.getUserById(userId);
  if (!authUser?.user) return json(200, { received: true, ignored: true, reason: "account_deleted" });

  const currentPeriod = data.current_billing_period || {};
  const periodEnd = typeof currentPeriod.ends_at === "string" ? currentPeriod.ends_at : null;
  const periodEndMillis = periodEnd ? Date.parse(periodEnd) : 0;
  const paddleStatus = String(data.status || "");
  const activeState = paddleStatus === "active" || paddleStatus === "trialing";
  const isWithinPeriod = !periodEnd || (Number.isFinite(periodEndMillis) && periodEndMillis > Date.now());
  const status = activeState && isWithinPeriod ? "pro" : "expired";
  const firstItem = Array.isArray(data.items) ? data.items[0] : null;
  const productId = firstItem?.price?.id || firstItem?.price_id || null;

  const { error } = await admin.from("subscriptions").upsert({
    user_id: userId,
    status,
    source_platform: "web",
    billing_provider: "paddle",
    provider_subscription_id: data.id,
    provider_customer_id: data.customer_id || null,
    product_id: productId,
    current_period_start: currentPeriod.starts_at || null,
    current_period_end: periodEnd,
    cancel_at_period_end: data.scheduled_change?.action === "cancel",
    last_verified_at: new Date().toISOString()
  }, { onConflict: "user_id" });

  if (error) return json(500, { error: "subscription_entitlement_update_failed" });
  return json(200, { received: true, status });
});
