# 军理刷题 · 网页版

《军理刷题》Web / PWA 版。当前仓库根目录为 **Kotlin/Wasm + Compose Multiplatform + Mochi Compose** 重写的新版；原纯静态 JavaScript 旧版完整保留在 [`legacy/`](./legacy/)，两版共用同一套数据与 hash 路由，可在抽屉菜单互相切换。

- 在线地址：https://surinchi.github.io/junli-quiz/
- 旧版入口：https://surinchi.github.io/junli-quiz/legacy/
- 新版说明、组件对照、手动手势与构建细节：[experimental/mochi-wasm/README.md](./experimental/mochi-wasm/README.md)
- 旧版架构与交接资料：[HANDOVER.md](./HANDOVER.md)

## 功能

- 刷题：顺序 / 随机 20 题 / 错题本 / 模拟考试（100 题、30 分钟），支持按存档统计的答题面板；手机底部弹出 Sheet，宽屏（≥768dp）题目面板停靠右侧并可关闭。
- 结果与回顾：考试 / 练习结果、只读题目与答案回顾（上一题 / 下一题、题目面板）。
- 速记、名词解释、带分类 chips 的全量搜索：题目按题干与选项（含正确答案）匹配，知识点与名词解释按内容匹配。
- 设置：自动下一题、停留时间（默认 0.7 秒）、取消二次确认（开启后选中答案即提交）、默认进入旧版、存档卡片显示项、清除记录 / 存档、数据迁移。
- 抽屉菜单：菜单项（设置 / 题库勘误/新增 / 反馈 / 开源软件许可 / 用户协议 / 切换版本），底部固定「作者 SurinChi / 贡献者 春离安然～」头像展示框；Android 设备额外显示「下载Android端」。
- 入站检测：根地址默认打开新版；在设置里开启「默认进入旧版」后自动跳转 `legacy/`（保留 hash），`?force=new` 可强制新版；浏览器不支持 Wasm GC 时自动跳转旧版并提示（`?fallback=1`）。
- 重要更新公告：版本更新后首次进入弹窗说明本次重要更新（内联开关可直接调整），点「知道了」后记录已读，之后可在设置中随时修改。
- 反馈与题库勘误/新增（FormSubmit，附件最多 5 个、总计 ≤ 10MB）。
- 离线 / PWA：根目录 `sw.js` 预缓存全部静态资源与题库，二次打开与离线刷新可用；旧版 `legacy/sw.js` 独立缓存（仅清理自己的 `junli-web-*` 缓存）；字体为按题库和界面文案裁剪的子集。

学习记录、存档、设置存在浏览器 `localStorage`（键 `junli_web_v1`），不会上传；新版与旧版共用该键，切换不丢数据。另有 `junli_default_version`（默认启动版本）、`junli_announcement_seen`（重要更新公告已读版本）、`junli_web_dock_panel`（宽屏题目面板停靠偏好）等辅助键。导出 / 导入为单个 `.json` 备份，格式与 Android 版通用：`app="junli-quiz"`、`formatVersion=1`，包含设置、题目记录与各类存档。

## 目录

```text
index.html / app.js / *.wasm     # 新版入口与编译产物（直接部署）
sw.js                              # 新版 Service Worker（由 deploy.mjs 生成）
mochi-resources/                   # 新版字体子集、图标与许可文本
data/ assets/ manifest.webmanifest # 新版使用的题库与图标
legacy/                            # 完整旧版（纯静态 HTML + CSS + JS，原逻辑保留）
experimental/mochi-wasm/           # 新版工程源码与说明（upstream/、build/ 不入库）
```

## 本地预览

```powershell
python -m http.server 8765 --directory .
```

打开 `http://127.0.0.1:8765/#/practice`（旧版：`http://127.0.0.1:8765/legacy/#/practice`）。

## 构建与发布

新版源码在 `experimental/mochi-wasm/`，需要 JDK 21+ 与 Gradle wrapper：

```bash
cd experimental/mochi-wasm
JAVA_HOME="C:/Program Files/Android/Android Studio/jbr" ./gradlew :app:wasmJsBrowserDistribution
node deploy.mjs
```

首次构建需浅克隆上游 `mochi-compose` 到 `upstream/`（详见实验目录 README）。`node deploy.mjs` 会把 `app/build/dist/wasmJs/productionExecutable` 下的 `index.html`、`app.js`、`app.js.LICENSE.txt`、`*.wasm`、`mochi-resources/` 同步到仓库根目录（先移除旧 `*.wasm` 与不再使用的资源文件），并按产物内容哈希重写根目录 `sw.js`；不触碰 `data/`、`assets/`、`legacy/`。提交并 push `main` 后 GitHub Pages 自动发布，`legacy/` 无需改动。

修改题库或界面文案后，建议重跑 `python experimental/mochi-wasm/tools/subset_fonts.py`（需 `pip install fonttools`）刷新 `experimental/mochi-wasm/fonts/` 下的字体子集，再重新构建；`data/` 单独更新时 Service Worker 会在下次打开时自动拉新（stale-while-revalidate）。
