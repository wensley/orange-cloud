import createMiddleware from "next-intl/middleware";
import type { NextRequest } from "next/server";
import { routing } from "./i18n/routing";

const handleI18n = createMiddleware(routing);

export default function middleware(request: NextRequest) {
	return handleI18n(request);
}

export const config = {
	// 排除 OAuth 回调（/oauth/callback 必须原样直达 route handler）、
	// Next 内部路径与所有带扩展名的静态资源。/api、/admin 与 /guides 已随 web 精简删除。
	matcher: ["/((?!oauth|_next|_vercel|.*\\..*).*)"],
};
