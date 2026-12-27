# 军理刷题 · 网页版

普通 Web / PWA 版，纯静态 HTML + CSS + JavaScript，无构建步骤、无第三方 JavaScript 依赖，可直接部署到 GitHub Pages。

- 在线地址：https://surinchi.github.io/junli-quiz/
- 题库、知识点、名词数据来自 Android 版 `app/src/main/assets/` 下的三个 JSON。
- 学习记录、存档、设置存在浏览器 `localStorage`（键 `junli_web_v1`），不会上传；换浏览器或清除站点数据后不同步。
- 支持：刷题（顺序/随机 20 题/错题本/模拟考试 100 题 30 分钟）、按存档统计的答题面板、知识点速记、名词解释、搜索、设置（自动下一题、停留时间、存档卡片显示项、清除记录/存档、更新检查）、抽屉菜单、反馈、题库更新（FormSubmit 随机别名，web 来源为本站自身）、PWA 离线缓存。
- 反馈/题库更新表单直接向 FormSubmit 匿名 alias 端点提交，包含应用版本、题库版本、浏览器 UA、用户填写内容和附件（最多 5 个，总计 ≤ 10MB）。网页浏览器会自动使用本站真实 Origin/Referer，不再使用 Android 版的 `feedback.surinchi.github.io` / `tiku.surinchi.github.io` 来源标识。
- 更新检查使用 Gitee 发行版 API：`https://gitee.com/api/v5/repos/surinchi/junli-quiz-releases/releases?direction=desc&per_page=30`；下载链接取 APK 附件的 `browser_download_url`。
- 发布更新后如需刷新 PWA 离线缓存，请同步递增 `sw.js` 里的 `CACHE` 版本号。

本地预览：

```powershell
python -m http.server 8765 --directory .
```

然后打开 `http://127.0.0.1:8765/?nosw#/practice`（`?nosw` 仅用于本地调试时禁用 Service Worker）。
