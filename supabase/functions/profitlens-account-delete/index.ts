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
  if (request.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: corsHeaders });
  }
  if (request.method !== "POST") {
    return json(405, { error: "method_not_allowed" });
  }

  const authorization = request.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) {
    return json(401, { error: "authentication_required" });
  }

  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return json(400, { error: "invalid_json" });
  }
  if (!body || typeof body !== "object" || (body as Record<string, unknown>).confirm !== true) {
    return json(400, { error: "explicit_confirmation_required" });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !anonKey || !serviceRoleKey) {
    return json(500, { error: "server_configuration_missing" });
  }

  const userClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false }
  });
  const { data: userData, error: userError } = await userClient.auth.getUser();
  if (userError || !userData.user) {
    return json(401, { error: "invalid_session" });
  }

  const admin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false }
  });
  const { data: subscription } = await admin
    .from("subscriptions")
    .select("billing_provider, provider_subscription_id")
    .eq("user_id", userData.user.id)
    .maybeSingle();

  if (subscription?.billing_provider === "paddle" && subscription.provider_subscription_id) {
    const paddleApiKey = Deno.env.get("PADDLE_API_KEY");
    const paddleBaseUrl = Deno.env.get("PADDLE_API_BASE") || "https://sandbox-api.paddle.com";
    if (!paddleApiKey) return json(503, { error: "paddle_cancellation_not_configured" });
    const cancelResponse = await fetch(
      paddleBaseUrl + "/subscriptions/" + encodeURIComponent(subscription.provider_subscription_id) + "/cancel",
      {
        method: "POST",
        headers: { Authorization: "Bearer " + paddleApiKey, "Content-Type": "application/json" },
        body: JSON.stringify({ effective_from: "immediately" })
      }
    );
    if (!cancelResponse.ok) return json(502, { error: "paddle_subscription_cancellation_failed" });
  }

  const { data: deletionRequest, error: requestError } = await admin
    .from("account_deletion_requests")
    .insert({ user_id: userData.user.id, status: "processing" })
    .select("id")
    .single();

  if (requestError || !deletionRequest?.id) {
    return json(500, { error: "deletion_request_record_failed" });
  }

  const userTables = [
    "ai_recommendations",
    "competitor_observations",
    "marketplace_connections",
    "product_snapshots",
    "research_reports",
    "scan_logs",
    "scan_jobs",
    "saved_products",
    "user_notifications",
    "calculation_records",
    "subscriptions",
    "profiles",
    "tracked_products"
  ];
  for (const table of userTables) {
    const { error: tableDeleteError } = await admin.from(table).delete().eq("user_id", userData.user.id);
    if (tableDeleteError) {
      await admin.from("account_deletion_requests")
        .update({ status: "failed", failure_code: "user_data_delete_failed", processed_at: new Date().toISOString() })
        .eq("id", deletionRequest.id);
      return json(500, { error: "user_data_deletion_failed", table });
    }
  }

  const { error: deletionError } = await admin.auth.admin.deleteUser(userData.user.id);
  if (deletionError) {
    await admin.from("account_deletion_requests")
      .update({ status: "failed", failure_code: "auth_user_delete_failed", processed_at: new Date().toISOString() })
      .eq("id", deletionRequest.id);
    return json(500, { error: "account_deletion_failed" });
  }

  await admin.from("account_deletion_requests")
    .update({ user_id: "00000000-0000-0000-0000-000000000000", status: "completed", processed_at: new Date().toISOString(), failure_code: null })
    .eq("id", deletionRequest.id);

  return json(200, { success: true });
});
