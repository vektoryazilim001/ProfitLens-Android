alter table public.subscriptions
  drop constraint if exists subscriptions_billing_provider_check;

alter table public.subscriptions
  add constraint subscriptions_billing_provider_check
  check (billing_provider in ('paddle', 'google_play', 'manual', 'stripe', 'iyzico', 'paytr'));

comment on column public.subscriptions.billing_provider is
  'Server-verified payment provider. Paddle is the initial web SaaS provider; Google Play is the Android provider.';
