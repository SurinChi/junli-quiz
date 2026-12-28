# 实验分支：Mochi Compose（Kotlin/Wasm）验证

> 本目录只属于 `exp/mochi-wasm` 实验分支，不影响仓库根目录的生产静态网页版。
> 目标：验证 Mochi Compose 网页版能否承载《军理刷题》的核心界面，并实测工具链、产物体积与浏览器行为。

## 结论速览（2026-12-28 实测）

**可运行，但暂不建议替换生产版。** 已用 Mochi 组件在 Chrome 中成功渲染真实题库第 1 题并支持选项交互；代价是构建链路从"零构建静态站点"变成 Gradle + Kotlin/Wasm + 上游源码镜像，首屏需下载约 **15–20 MB**（生产版约 1.3 MB，约 12 倍）。

## 环境要求（已实测）

- **JDK 21+**：上游 `docs/zh_CN/guide/web.md` 明确要求 JDK 21；本机用 Android Studio 自带 JDK 25（`C:\Program Files\Android\Android Studio\jbr`）构建成功。系统默认 JDK 17 不可用。
- Gradle 9.3.0（wrapper 已附带，`distributionUrl` 用腾讯云镜像）
- Kotlin 2.3.21 / Compose Multiplatform 1.12.2
- 首次构建自动下载 Node.js、Yarn、Binaryen、Skiko Wasm 运行时；完整全量编译约 3–5 分钟，增量约 3 分钟

## 构建与本地预览

```bash
# 1. 浅克隆上游源码（gitignore 掉，不提交）
git clone --depth 1 https://github.com/feice11/mochi-compose.git upstream
# 在 upstream/gradle.properties 追加 mochi.web=true（本仓库已包含该文件修改，但 upstream/ 被忽略）

# 2. 使用 JDK 21+ 编译
JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" ./gradlew :app:wasmJsBrowserDistribution

# 3. 本地预览（不可 file:// 打开）
python -m http.server 8766 --directory app/build/dist/wasmJs/productionExecutable
```

`settings.gradle.kts` 用 `includeBuild("upstream")` + `dependencySubstitution` 把 `ui.feice.mochi:mochi-compose-web` 映射到上游 `:web:mochi-compose`，不修改上游源码；Maven Central 的 `0.8.1` 只有 Android 与 desktop JVM 变体，没有 wasmJs 产物。

## 实测产物体积

| 文件 | 大小 | 说明 |
|---|---|---|
| `skiko.wasm` | 8.25 MiB | Skia 图形运行时（Compose Multiplatform Wasm 固定成本） |
| `app.<hash>.wasm` | 3.05 MiB | 应用代码 + Mochi 组件 |
| `app.js` | 514 KiB | JS 胶水 + `@js-joda/core` |
| `mochi-resources/font/noto_sans_common.ttf` | 1.66 MiB | 常用汉字子集 |
| `mochi-resources/files/font/noto_sans.ttf` | 887 KiB | 可变字重基础字体 |
| `mochi-resources/mochi-icons/*` | 952 KiB | Lucide 图标索引 |
| `data/questions.json` 等 | 456 KiB | 直接复用生产版题库 |
| 其余示例资源/源码映射 | ~3.5 MiB | 可裁剪（serif/mono/示例图片/app.js.map） |

- 当前未裁剪总计 **20 MB**；裁剪冗余后约 **15–16 MB**，生产版为 **1.3 MB**（约 12 倍）。
- 字体覆盖：题库 + 知识点 + 名词共 1648 个不同字符，自带两款 Noto 字体覆盖 1642 个，缺 `Ⅱ ① ② ③ ④ 䜣`（6 个，需补字形或回退字体）。

## 已验证 / 发现的坑

1. **中文渲染必须自带字体**：上游注释写明"网页画布读不到系统字体，必须自带"。已按上游做法注册 `noto_sans` 可变字体（400/500/600/700 + `FontVariation`）并加载 `noto_sans_common.ttf` 预加载常用字；Chrome 无头模式已确认中文题干、选项正常显示。
2. **Wasm JS interop 需显式转换**：`fetch(...).text().await<String>()` 会抛 `RuntimeError: illegal cast`，必须 `await<JsString>().toString()` 并加 `@OptIn(ExperimentalWasmJsInterop::class)`。
3. **`MochiListRow` 标题单行截断**：源码硬编码 `maxLines = 1`，而题干常超过一行；任何题目页都需要自写多行题干 Composable，无法"纯组件拼装"。
4. **浏览器原生能力要重做**：导入/导出文件、FormSubmit 附件上传、localStorage 存档、hash 路由与 PWA Service Worker 均需浏览器侧 interop 适配（`MochiViewport` 自带 history/popstate 返回守卫，需与现有 hash 路由协调）。
5. **构建依赖上游内部脚本**：`:web:mochi-compose` 通过 Gradle `Sync` 镜像上游各模块源码并过滤替换，不是稳定发布产物；上游升级可能破坏构建。
6. **无构建步骤优势丢失**：GitHub Pages 不能直接跑 Gradle，需把编译出的 Wasm/JS/字体二进制提交进仓库，每次发版先本地构建。

## 与生产版的关系

- 题库 JSON 与备份格式（`formatVersion=1`）继续复用根目录 `data/` 与 `localStorage['junli_web_v1']`。
- 本实验**不会**改动根目录生产静态版；是否合并需另行评估，且**未 push 到 GitHub**。
