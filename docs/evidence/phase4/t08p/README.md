# T08P 证据说明（音乐页与全局播放器）

- 构建：`npx vue-tsc --noEmit && npx vite build --outDir dist-player --emptyOutDir`（apps/web，不触碰他人 `dist/`；验证后已删除 `dist-player/`）。
- 静态服务：`.local/t07e/serve.cjs apps/web/dist-player 4188`（独立临时副本，SIGTERM 前仅本任务使用；结束后已停止，PID 34736）。
- 验证脚本：`verify.cjs`（同 `.local/t08p/verify.cjs`），真实 Chrome headless + Playwright，`verify.log` / `verify-report.json` 为原始输出：**32/32 通过**。
- 边界桩（明确标注）：运行时 8080 后端尚未提供 `/api/v1/music`（由 T08B 实现），因此**仅**在 Playwright 请求边界拦截并返回合成数据：
  - `GET /api/v1/music?page=&size=`：14 首合成曲目分 2 页（含无音频仅外链、首播失败后成功、解码失败、404 等场景）；无任何真实曲目数据。
  - `https://music.test.local/audio/*.wav`：内存生成的 2 秒 440/660Hz PCM WAV（无版权素材），用于可重复播放。
  - `GET /api/v1/settings`：真实请求后仅在测试边界追加 `navigation` 中的 `music`（默认种子导航不含 music），以及在 disabled/volume 用例中覆盖 `player`。静态构建、路由外壳、设置其余字段均为真实。
- 覆盖：首次加载不预取音频（`preload="none"`、无 `src`）；显式点击才加载；播放/暂停/继续不重载；客户端路由切换（/music → /articles → / → /music）保持同一 `<audio>` 节点、时间连续、不重复请求；上一首/下一首；进度与时长；初始音量遵循设置 50，音量滑块/静音；503 与解码失败与 404 均展示错误并可重试恢复；仅外链曲目无播放按钮、`target=_blank rel=noopener noreferrer`；分页按需获取；空态、错误态与重试；站点 `player.enabled=false` 停止播放并隐藏 dock、显示提示；重新启用应用新音量 70；360/768 下 dock 不遮挡页脚且无横向溢出；键盘 Tab 焦点可见、Enter 可操作 dock。
- 截图（`music-playing-*.png` 为本地测试数据+合成曲目）：360/768/1440 浅色与 1440/360 深色。`music-error-1440-light.png` 为 fullPage 截图拼接伪影（fixed dock 在 fullPage 截图出现在中部），非布局问题；同次运行的非 fullPage 截图与页脚遮挡断言说明实际布局正确。
- 未验证：与 T08B 真实 `/api/v1/music` 的联合验证（接口尚未上线）；外部真实音源可达性；中/日文界面人工复核仅做资源完整性检查。
