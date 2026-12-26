import { createClient } from "npm:@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8"
};

function json(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: corsHeaders });
  if (request.method !== "POST") return json(405, { error: "method_not_allowed" });

  const authorization = request.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) return json(401, { error: "authentication_required" });

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const apiKey = Deno.env.get("PADDLE_API_KEY");
  const priceId = Deno.env.get("PADDLE_PRO_PRICE_ID");
  const apiBase = Deno.env.get("PADDLE_API_BASE") || "https://sandbox-api.paddle.com";
  const checkoutUrl = Deno.env.get("PADDLE_CHECKOUT_URL");
  if (!supabaseUrl || !anonKey || !apiKey || !priceId) {
    return json(503, { error: "paddle_checkout_not_configured" });
  }

  const userClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false }
  });
  const { data: userData, error: userError } = await userClient.auth.getUser();
  if (userError || !userData.user) return json(401, { error: "invalid_session" });

  const payload: Record<string, unknown> = {
    items: [{ price_id: priceId, quantity: 1 }],
    collection_mode: "automatic",
    custom_data: {
      supabase_user_id: userData.user.id,
      product_id: "profitlens_pro_monthly"
    }
  };
  if (checkoutUrl) payload.checkout = { url: checkoutUrl };

  const response = await fetch(apiBase + "/transactions", {
    method: "POST",
    headers: {
      Authorization: "Bearer " + apiKey,
      "Content-Type": "application/json",
      "Paddle-Version": "1"
    },
    body: JSON.stringify(payload)
  });
  const result = await response.json().catch(() => ({}));
  if (!response.ok) return json(502, { error: "paddle_transaction_creation_failed" });
  const url = result?.data?.checkout?.url;
  if (typeof url !== "string" || !url.startsWith("https://")) {
    return json(502, { error: "paddle_checkout_url_missing" });
  }
  return json(200, { url, transaction_id: result.data.id });
});
