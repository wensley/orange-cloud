// 精简版 custom-worker：只包一层 OpenNext 生成的 worker（fetch + 缓存层 DO 类）。
// 原版的 scheduled()（每日榜单抓取、IndexNow 推送、Apple 退款兜底）已随 web 精简删除，
// wrangler.jsonc 里也不再配 cron；本文件保留只是因为 wrangler 的 main 仍指向它，
// 且 OpenNext 的 custom-worker 形态要求一个入口文件。
// 若将来不需要自定义入口，可把 wrangler.jsonc 的 main 改回 ".open-next/worker.js" 并删本文件。

// @ts-ignore .open-next/worker.js 在 `opennextjs-cloudflare build` 时生成
import { default as handler } from "./.open-next/worker.js";

export default {
	fetch: handler.fetch,
} satisfies ExportedHandler<CloudflareEnv>;

// @ts-ignore .open-next/worker.js 在 build 时生成
export { DOQueueHandler, DOShardedTagCache, BucketCachePurge } from "./.open-next/worker.js";
