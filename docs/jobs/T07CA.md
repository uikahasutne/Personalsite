T07CA · 先读 docs/jobs/T07C.md，执行其中全部后台界面任务，独占 apps/admin/，不改 server、Git、根锁或现有服务。按契约与 T07CB 并行，pnpm --filter @blog/admin 的 lint、typecheck、build 和真实浏览器验证。新 API 未部署时只允许在临时测试脚本边界模拟，明确标注未联调。按 WORKER.md 报告。
