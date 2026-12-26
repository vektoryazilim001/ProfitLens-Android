import { createClient } from "npm:@supabase/supabase-js@2";
import { importPKCS8, SignJWT } from "npm:jose@5.9.6";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8"
};

function json(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

function base64Url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

async function sha256Base64Url(value: string): Promise<string> {
  return base64Url(new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value))));
}

async function sha256Hex(value: string): Promise<string> {
  const bytes = new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value)));
  return [...bytes].map(byte => byte.toString(16).padStart(2, "0")).join("");
}

async function googleAccessToken(serviceAccount: { client_email: string; private_key: string }): Promise<string> {
  const privateKey = await importPKCS8(serviceAccount.private_key, "RS256");
  const now = Math.floor(Date.now() / 1000);
  const assertion = await new SignJWT({
    scope: "https://www.googleapis.com/auth/androidpublisher"
  })
    .setProtectedHeader({ alg: "RS256", typ: "JWT" })
    .setIssuer(serviceAccount.client_email)
    .setSubject(serviceAccount.client_email)
    .setAudience("https://oauth2.googleapis.com/token")
    .setIssuedAt(now)
    .setExpirationTime(now + 3600)
    .sign(privateKey);

  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion
    })
  });
  if (!response.ok) throw new Error("google_oauth_token_failed");
  const payload = await response.json();
  if (typeof payload.access_token !== "string") throw new Error("google_oauth_token_missing");
  return payload.access_token;
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: corsHeaders });
  if (request.method !== "POST") return json(405, { error: "method_not_allowed" });

  const authorization = request.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) return json(401, { error: "authentication_required" });

  let body: Record<string, unknown>;
  try {
    body = await request.json();
  } catch {
    return json(400, { error: "invalid_json" });
  }

  const purchaseToken = typeof body.purchase_token === "string" ? body.purchase_token.trim() : "";
  const productId = typeof body.product_id === "string" ? body.product_id.trim() : "";
  const clientAccountHash = typeof body.obfuscated_account_id === "string" ? body.obfuscated_account_id : "";
  if (!purchaseToken || !productId || !clientAccountHash) return json(400, { error: "purchase_fields_required" });

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const serviceAccountJson = Deno.env.get("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON");
  const packageName = Deno.env.get("GOOGLE_PLAY_PACKAGE_NAME") || "com.profitlens.app";
  const expectedProductId = Deno.env.get("GOOGLE_PLAY_SUBSCRIPTION_PRODUCT_ID") || "profitlens_pro_monthly";
  if (!supabaseUrl || !anonKey || !serviceRoleKey || !serviceAccountJson) {
    return json(503, { error: "google_play_verification_not_configured" });
  }
  if (productId !== expectedProductId) return json(400, { error: "unknown_subscription_product" });

  const userClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false }
  });
  const { data: userData, error: userError } = await userClient.auth.getUser();
  if (userError || !userData.user) return json(401, { error: "invalid_session" });

  const expectedAccountHash = await sha256Base64Url(userData.user.id);
  if (clientAccountHash !== expectedAccountHash) return json(403, { error: "purchase_account_mismatch" });

  let serviceAccount: { client_email: string; private_key: string };
  try {
    serviceAccount = JSON.parse(serviceAccountJson);
  } catch {
    return json(503, { error: "google_play_service_account_invalid" });
  }
  if (!serviceAccount.client_email || !serviceAccount.private_key) {
    return json(503, { error: "google_play_service_account_incomplete" });
  }

  try {
    const googleToken = await googleAccessToken(serviceAccount);
    const url = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/"
      + encodeURIComponent(packageName)
      + "/purchases/subscriptionsv2/tokens/"
      + encodeURIComponent(purchaseToken);
    const googleResponse = await fetch(url, {
      headers: { Authorization: "Bearer " + googleToken }
    });
    if (!googleResponse.ok) {
      return json(502, { error: "google_play_purchase_lookup_failed" });
    }
    const purchase = await googleResponse.json();
    const externalAccountHash = purchase.externalAccountIdentifiers?.obfuscatedExternalAccountId;
    if (externalAccountHash !== expectedAccountHash) {
      return json(403, { error: "google_play_account_binding_mismatch" });
    }

    const lineItems = Array.isArray(purchase.lineItems) ? purchase.lineItems : [];
    const lineItem = lineItems.find((item: Record<string, unknown>) => item.productId === expectedProductId);
    if (!lineItem) return json(403, { error: "subscription_product_not_in_purchase" });

    const expiryTime = typeof lineItem.expiryTime === "string" ? lineItem.expiryTime : null;
    const expiryMillis = expiryTime ? Date.parse(expiryTime) : 0;
    const state = String(purchase.subscriptionState || "");
    const stateAllowsAccess = [
      "SUBSCRIPTION_STATE_ACTIVE",
      "SUBSCRIPTION_STATE_IN_GRACE_PERIOD",
      "SUBSCRIPTION_STATE_CANCELED"
    ].includes(state);
    const active = stateAllowsAccess && Number.isFinite(expiryMillis) && expiryMillis > Date.now();
    const tokenHash = await sha256Hex(purchaseToken);
    const autoRenewEnabled = lineItem.autoRenewingPlan?.autoRenewEnabled;
    const subscription = {
      user_id: userData.user.id,
      status: active ? "pro" : "expired",
      source_platform: "google_play",
      billing_provider: "google_play",
      provider_subscription_id: tokenHash,
      purchase_token_hash: tokenHash,
      product_id: expectedProductId,
      current_period_start: purchase.startTime || null,
      current_period_end: expiryTime,
      cancel_at_period_end: autoRenewEnabled === false,
      last_verified_at: new Date().toISOString()
    };

    const admin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { persistSession: false, autoRefreshToken: false }
    });
    const { error: updateError } = await admin
      .from("subscriptions")
      .upsert(subscription, { onConflict: "user_id" });
    if (updateError) return json(500, { error: "subscription_entitlement_update_failed" });

    return json(200, {
      status: subscription.status,
      source_platform: "google_play",
      current_period_end: expiryTime,
      cancel_at_period_end: subscription.cancel_at_period_end
    });
  } catch {
    return json(502, { error: "google_play_verification_failed" });
  }
});
