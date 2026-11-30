# Orange Cloud Web — 精简版（分支 `web-simplified-oauth`）

The landing page and OAuth callback relay for Orange Cloud, deployed on Cloudflare Workers.
精简自官方 `apps/web`（2.2.0），只保留落地页 + OAuth 回调中转；购买、后台、榜单、SEO/GEO 全部删除。
参考了 rento666/orange-cloud-self 的精简思路，但**没有用它的域名、没有用它的旧版本代码**，全部改动都在 2.2.0 底子上重做。

## What this app does

- **Landing page** in 13 locales via `next-intl`, `localePrefix: "as-needed"` — English at `/`, others at `/zh-Hans` etc. Also serves `/privacy`, `/terms`, `/contact` (linked from the apps).
- **OAuth callback relay** at `/oauth/callback` ([route.ts](src/app/oauth/callback/route.ts)): Cloudflare OAuth only accepts `https` redirect URIs, so this route 302-redirects the authorization `code` and `state` straight to the app's custom scheme (`orangecloud://oauth/callback`). It stores nothing and never exchanges the code — the token exchange and `state` validation happen on-device, secured by PKCE.
- **Nothing else**: no storefront, no Stripe / Apple IAP, no admin dashboard, no D1 database, no cron, no IndexNow, no guides section.

## Stack

- Next.js 16 (App Router) + React 19
- `next-intl` for routing/messages — translations live in [`src/messages/`](src/messages/)
- Tailwind CSS 4
- Deployed to Cloudflare Workers with [`@opennextjs/cloudflare`](https://opennext.js.org/cloudflare); config in [`wrangler.jsonc`](wrangler.jsonc)

## Gotchas (read before touching routing or deploying)

- `/oauth/callback` sits **outside** the `[locale]` segment, and the middleware matcher in [`src/middleware.ts`](src/middleware.ts) explicitly excludes `oauth` — the callback must reach the route handler untouched. Don't let locale routing swallow it.
- On Cloudflare Workers, next-intl's middleware must be an **edge `middleware.ts`** — the Next 16 `proxy.ts` convention runs on the Node runtime, which Workers doesn't support.
- The screenshot gallery images live in `public/shots/<locale>/` (`01_dashboard.jpg` …); zh-HK reuses the zh-Hant set.
- The changelog section reads the static `@orange-cloud/changelog` package directly (`live: true` entries only). No D1, no release-state gating anymore — a version appears as soon as it is marked live in the changelog package.
- The Android download entry has been removed. There is no `/api/geo` region check and no direct APK download anymore.

## Configure your own domain

Two places, keep them identical (default is `orange.zhcn.xyz`):

1. `wrangler.jsonc` → `routes[0].pattern`
2. `src/lib/site/urls.ts` → `NEXT_PUBLIC_SITE_URL` env var (see [`.env.example`](.env.example))

Then register `https://<your-domain>/oauth/callback` as the redirect URI of **your own** Cloudflare OAuth client — see the self-hosted OAuth checklist in the project handoff doc (not committed to git).

## Develop

From the repo root (pnpm workspace):

```bash
pnpm install
pnpm dev          # turbo dev --filter=web → next dev on http://localhost:3000
```

Or inside `apps/web/`:

```bash
pnpm dev          # Next.js dev server
pnpm preview      # build with OpenNext and preview on the Workers runtime
pnpm cf-typegen   # regenerate cloudflare-env.d.ts after changing wrangler.jsonc
```

## Deploy

```bash
# first time in your own account, inside apps/web/:
wrangler r2 bucket create orange-cloud-web-cache

# from the repo root:
pnpm --filter web run deploy
# or inside apps/web/:
pnpm run deploy   # opennextjs-cloudflare build && deploy
```
Do not run `pnpm deploy` at the repo root: the root package.json has no `deploy` script (only `deploy:web` via turbo).

## What was removed (vs official 2.2.0)

| Area | Removed |
| --- | --- |
| Storefront | `src/app/[locale]/buy/*`, `src/lib/buy`, `BuyCheckout`, `BuyCodeResult`, `BindEmailForm`, `RecoverCodeForm`, `RefundRequestForm`, `ResetDevicesForm`, `src/lib/codes`, `src/lib/stripe`, `public/orange-cloud.apk`, `public/android/latest.json` |
| Apple / Play IAP | `src/lib/appstore`, `src/lib/asc`, `src/lib/play`, `src/app/api/apple/*`, `src/app/api/asc/*`, `src/app/api/play/*`, `src/app/api/checkout/*`, `src/app/api/stripe/*`, deps `jose` + `@peculiar/x509` |
| Admin | `src/app/admin/*`, `src/app/api/admin/*`, `src/lib/admin`, `src/lib/dashboard`, `src/components/dashboard/*` |
| Ranks / IndexNow / SEO-GEO | `src/lib/ranks`, `src/lib/indexnow`, `src/lib/guides`, `src/app/[locale]/guides/*`, `src/app/api/guides/*`, `src/app/api/ranks/*`, `src/app/api/geo/*`, `src/app/api/indexnow/*`, `public/llms.txt`, IndexNow key file, Baidu verify file, `HomeRankBadge`, `custom-worker.ts` scheduled() + `wrangler.jsonc` crons |
| Backend state | `migrations/` (D1), `src/lib/livestate`, `src/lib/ledger`, `src/lib/notify`, `wrangler.jsonc` D1 + `send_email` + `APPLE_IAP_*` vars, `src/lib/sibling` (Apolu cross-promo) |
| Kept | Landing page, `/privacy` `/terms` `/contact`, `/oauth/callback`, `sitemap.xml` (static pages only), `robots.txt` (`/oauth/` disallowed), R2 incremental cache, `public/shots`, `public/og`, `public/icons`, badge SVGs |

Known leftovers (harmless, noted for the next pass): `src/messages/*.json` still contain unused `buy`/`guides` keys; `PhoneDemo.tsx` contains a demo mock account literally named `o-c.do` (display-only mock data, not a URL reference).
