# 军理刷题 · 网页版

普通 Web / PWA 版，纯静态 HTML + CSS + JavaScript，无构建步骤、无第三方 JavaScript 依赖，可直接部署到 GitHub Pages。

> 维护/交接请阅读 [HANDOVER.md](./HANDOVER.md)（架构、数据格式、发布与排障清单）。

- 在线地址：https://surinchi.github.io/junli-quiz/
- 题库、知识点、名词数据来自 Android 版 `app/src/main/assets/` 下的三个 JSON。
- 学习记录、存档、设置存在浏览器 `localStorage`（键 `junli_web_v1`），不会上传；换浏览器或清除站点数据后不同步。
- 支持：刷题（顺序/随机 20 题/错题本/模拟考试 100 题 30 分钟）、按存档统计的答题面板、模拟考试/练习结束后从结果页进入**只读题目与答案回顾**（上一题/下一题、题目面板，不允许选择或修改答案）、知识点速记、名词解释、**带分类 chips 的搜索**（全部 / 题目 / 刷题 / 知识点 / 名词）、设置（自动下一题、停留时间默认 0.7 秒、存档卡片显示项、清除记录/存档、数据迁移）、抽屉菜单（含致谢“春离安然～”头像行，仅点按效果不跳转）、反馈、题库更新（FormSubmit 随机别名，web 来源为本站自身）、PWA 离线缓存。
- 版本 1.19；导出/导入为单个 `.json` 备份文件（不是 ZIP），格式与 Android 版共用：`app="junli-quiz"`、`formatVersion=1`，包含设置、questionRecords、quizSaves、knowledgeSaves、termSaves（字段 `timeSpentMillis`、大写 `mode`）。覆盖导入替换本机全部数据与设置；融合导入累加题目记录、同 ID 存档取更新时间较新的一份并保留本机设置。Android 与 Web 的导出文件可互相导入。
- 停留时间默认 0.7 秒；旧版 localStorage 里恰好是旧默认值 3.0 的，会在首次加载时一次性迁移到 0.7，其他自定义值保留。
- 布局适配手机、平板和电脑：≥700px 时改为带圆角的宽屏应用容器，内容居中限宽，练习模式为两列卡片，题目面板为 8 列网格；手机保持全屏单列。
- 网页版不包含检查/下载更新功能，设置页没有更新区域，也不会在启动时请求 Gitee。
- 反馈/题库更新表单直接向 FormSubmit 匿名 alias 端点提交，包含应用版本、题库版本、浏览器 UA、用户填写内容和附件（最多 5 个，总计 ≤ 10MB）。网页浏览器会自动使用本站真实 Origin/Referer，不再使用 Android 版的 `feedback.surinchi.github.io` / `tiku.surinchi.github.io` 来源标识。
- 发布更新后如需刷新 PWA 离线缓存，请同步递增 `sw.js` 里的 `CACHE` 版本号。

本地预览：

```powershell
python -m http.server 8765 --directory .
```

然后打开 `http://127.0.0.1:8765/?nosw#/practice`（`?nosw` 仅用于本地调试时禁用 Service Worker）。
