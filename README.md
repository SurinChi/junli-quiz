# 军理刷题 · 网页版

《军理刷题》Web / PWA 版。当前仓库根目录为 **Kotlin/Wasm + Compose Multiplatform + Mochi Compose** 重写的新版；原纯静态 JavaScript 旧版完整保留在 [`legacy/`](./legacy/)，两版共用同一套数据与 hash 路由，可在抽屉菜单互相切换。

- 在线地址：https://surinchi.github.io/junli-quiz/
- 旧版入口：https://surinchi.github.io/junli-quiz/legacy/
- 新版说明、组件对照、手动手势与构建细节：[experimental/mochi-wasm/README.md](./experimental/mochi-wasm/README.md)
- 旧版架构与交接资料：[HANDOVER.md](./HANDOVER.md)

## 功能

- 刷题：顺序 / 随机 20 题 / 错题本 / 模拟考试（100 题、30 分钟），支持按存档统计的答题面板；手机底部弹出 Sheet，宽屏（≥768dp）题目面板停靠右侧并可关闭。
- 结果与回顾：考试 / 练习结果、只读题目与答案回顾（上一题 / 下一题、题目面板）。
- 速记、名词解释、带分类 chips 的全量搜索。
- 设置：自动下一题、停留时间（默认 0.7 秒）、存档卡片显示项、清除记录 / 存档、数据迁移。
- 抽屉菜单：Android 设备显示「下载Android端」，所有设备提供「切回旧版」。
- 反馈与题库更新（FormSubmit，附件最多 5 个、总计 ≤ 10MB）。

学习记录、存档、设置存在浏览器 `localStorage`（键 `junli_web_v1`），不会上传；新版与旧版共用该键，切换不丢数据。导出 / 导入为单个 `.json` 备份，格式与 Android 版通用：`app="junli-quiz"`、`formatVersion=1`，包含设置、题目记录与各类存档。

## 目录

```text
index.html / app.js / *.wasm     # 新版入口与编译产物（直接部署）
mochi-resources/ composeResources/ # 新版图标、字体等资源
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
```

首次构建需浅克隆上游 `mochi-compose` 到 `upstream/`（详见实验目录 README）。构建完成后将 `app/build/dist/wasmJs/productionExecutable` 下的 `index.html`、`app.js`、`app.js.LICENSE.txt`、`*.wasm`、`mochi-resources/`、`composeResources/` 复制到仓库根目录（先移除旧的 `*.wasm`），提交并 push `main`，GitHub Pages 会自动发布。`legacy/` 无需改动。
