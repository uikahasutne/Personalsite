# T07W evidence

- `verify.log` / `verify-report.json` (.local/t07w): 35/35 checks from `verify.cjs`, real Chrome headless against production build `apps/web/dist` on isolated 127.0.0.1:4187 (static server `.local/t07e/serve.cjs`, /api proxied to 127.0.0.1:8080). **Boundary stub clearly marked**: at run time the 8080 process was still the old T04 jar, so ONLY `GET /api/v1/settings` and `GET /api/v1/media/{32hex}` were fulfilled via Playwright route interception with synthetic stub values; health/articles/categories/archives hit the real server.
- `real-probe.log`: follow-up probe after the 8080 backend was replaced with the V4 build serving real `GET /api/v1/settings` (revision 0 defaults). No stubs; default settings render, navigation and SEO title update, zero page errors.
- Screenshots (all show stub-sourced settings values; captions/screen-crop only, no credentials): `home-1440-light.png`, `articles-1440-light.png`, `articles-1440-dark.png`, `home-768-light.png`, `home-768-light-reduced.png`, `home-360-light.png`, `home-360-menu-light.png`.

## 复核补丁（visibilitychange 重读与脚本路径）

- `verify.cjs` / `real-probe.cjs`：从 `docs/evidence/phase3/t07w/` 运行时 `ROOT` 改为向上四级；运行输出统一写到 `.local/t07w/rerun`（含 `verify.log`、`verify-report.json`、`screenshots/`、`real-probe.log`），本目录原始报告、原始日志与截图保持不变。
- `visibility-verify.cjs`：针对 `visibilitychange` 的定向真实浏览器验证（无桩，直连 127.0.0.1:8080 的 V4 `GET /api/v1/settings`，仅第二条响应在浏览器边界拦截返回标记 payload 以证明刷新生效），输出在 `.local/t07w/vis/verify.log` 与 `.local/t07w/vis/verify-report.json`。覆盖：初始加载 1 次真实 200；隐藏态不发请求；可见时重读并应用；再次可见回到真实默认值；卸载后监听已移除不再请求；路由导航仍重读。
