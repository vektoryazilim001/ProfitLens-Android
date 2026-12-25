import { createClient } from "@supabase/supabase-js";

// Same browser-session strategy as Vektör Stock: keep the client bundled
// with the application and consume the auth callback from the URL fragment.
const SUPABASE_URL = import.meta.env.VITE_SUPABASE_URL || "https://viiyfnexmxdacoywwedc.supabase.co";
const SUPABASE_PUBLISHABLE_KEY = import.meta.env.VITE_SUPABASE_PUBLISHABLE_KEY || "sb_publishable_RntdU5tnK7YcCQCP7kROKw_Nyprkue0";

export const supabase = createClient(SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY, {
  auth: { flowType: "implicit", detectSessionInUrl: true, persistSession: true, autoRefreshToken: true },
});
