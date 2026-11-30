// 精简版站点 URL 清单：只剩落地页 + 法务/联系页（/privacy、/terms、/contact）。
// 指南、购买页、后台、榜单等已随 web 精简一并删除，sitemap 只读这里。
//
// 站点地址可配置：部署时设置 NEXT_PUBLIC_SITE_URL（例如 https://orange.zhcn.xyz），
// 未设置时默认 https://orange.zhcn.xyz。注意：改了域名要同步改 wrangler.jsonc 的
// routes，以及 Cloudflare OAuth client 里注册的 redirect URI。

import { routing } from "../../i18n/routing";

export const SITE_URL =
	process.env.NEXT_PUBLIC_SITE_URL?.replace(/\/$/, "") ?? "https://orange.zhcn.xyz";
export const SITE_HOST = new URL(SITE_URL).host;

export type SiteUrlEntry = {
	url: string;
	/** 内容版本 'YYYY-MM-DD'：sitemap 的 <lastmod>。改了页面内容就把日期往前推。 */
	updated: string;
	/** 同一内容的各语言 URL（hreflang），键为 locale；无多语言版本时省略 */
	languages?: Record<string, string>;
};

/** 落地页 / 法务页 */
const STATIC_PAGES: { path: string; updated: string }[] = [
	{ path: "", updated: "2026-11-30" },
	{ path: "/privacy", updated: "2026-06-12" },
	{ path: "/terms", updated: "2026-06-12" },
	{ path: "/contact", updated: "2026-06-12" },
];

/** 站内绝对 URL：默认语言无前缀（与 next-intl 的 as-needed 一致） */
export function localeUrl(locale: string, path: string): string {
	const prefix = locale === routing.defaultLocale ? "" : `/${locale}`;
	return `${SITE_URL}${prefix}${path}`;
}

/** 全站可索引条目（静态页，带 hreflang 分组）。 */
export function siteUrls(): SiteUrlEntry[] {
	return STATIC_PAGES.map(({ path, updated }) => ({
		url: localeUrl(routing.defaultLocale, path),
		updated,
		languages: Object.fromEntries(routing.locales.map((locale) => [locale, localeUrl(locale, path)])),
	}));
}

/** 摊平成「一个 URL 一行」。 */
export function indexableUrls(): { url: string; updated: string }[] {
	const seen = new Map<string, string>();
	for (const entry of siteUrls()) {
		seen.set(entry.url, entry.updated);
		for (const url of Object.values(entry.languages ?? {})) seen.set(url, entry.updated);
	}
	return [...seen].map(([url, updated]) => ({ url, updated }));
}
