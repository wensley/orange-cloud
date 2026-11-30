import { NextRequest, NextResponse } from "next/server";

// OAuth 回调中转：Cloudflare 只接受 https redirect_uri，
// 此路由将授权码 302 透传给 App（iOS / Android 共用）的自定义 scheme。
// 不存 code、不换 Token、不验 state（验证在 App 端做，PKCE 保证安全）。
// 自建部署时，本路由的公开地址就是 redirect_uri：
//   https://<你的域名>/oauth/callback（默认 https://orange.zhcn.xyz/oauth/callback），
// 必须与你自建 Cloudflare OAuth client 里注册的 redirect URI 逐字一致，
// 且 App 端 OAuthConfig 里的 redirectURI 也要改成同一地址。
const APP_CALLBACK = "orangecloud://oauth/callback";

// 回调带授权码，禁止任何缓存：302 响应加 no-store，防止中间缓存复用旧 code/state。
function redirectNoStore(url: string) {
	const res = NextResponse.redirect(url, { status: 302 });
	res.headers.set("Cache-Control", "no-store, no-cache, must-revalidate");
	res.headers.set("Pragma", "no-cache");
	res.headers.set("Referrer-Policy", "no-referrer");
	return res;
}

export async function GET(request: NextRequest) {
	const { searchParams } = request.nextUrl;

	const code = searchParams.get("code");
	const state = searchParams.get("state");
	const error = searchParams.get("error");

	// Cloudflare 返回错误（用户拒绝授权等）：保留 state 供 App 做请求关联校验
	if (error) {
		const errorDesc = searchParams.get("error_description") ?? error;
		const url = new URL(APP_CALLBACK);
		url.searchParams.set("error", errorDesc);
		if (state) url.searchParams.set("state", state);
		return redirectNoStore(url.toString());
	}

	// 缺少必要参数
	if (!code || !state) {
		return redirectNoStore(`${APP_CALLBACK}?error=invalid_response`);
	}

	const appCallbackUrl = new URL(APP_CALLBACK);
	appCallbackUrl.searchParams.set("code", code);
	appCallbackUrl.searchParams.set("state", state);

	return redirectNoStore(appCallbackUrl.toString());
}
