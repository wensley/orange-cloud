import type { MetadataRoute } from "next";
import { siteUrls } from "@/lib/site/urls";

// URL 清单见 src/lib/site/urls.ts（精简版：只剩落地页 + 法务/联系页）。
export default function sitemap(): MetadataRoute.Sitemap {
	return siteUrls().map((entry) => ({
		url: entry.url,
		lastModified: new Date(entry.updated),
		...(entry.languages ? { alternates: { languages: entry.languages } } : {}),
	}));
}
