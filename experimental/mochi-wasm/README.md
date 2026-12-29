# 实验分支：Mochi Compose（Kotlin/Wasm）全量组件替换验证

> 本目录属于 `exp/mochi-wasm` 分支；2026-12-28 起新版已部署到仓库根目录全站，旧版完整保留在 `legacy/`（见文末「上线方案」）。
> 目标：**完整保留网页版原有功能与页面布局，仅把 UI 组件替换为 Mochi Compose，并与 Android 端 UI 对齐**。

## 结论速览（2026-12-28 实测）

**全量功能与布局可跑通；新版已切换至仓库根目录全站，旧版完整保留在 `legacy/`。**

- 已按 Android 端 `ui/` 布局重写全部 **15 个路由**：`practice`、`mode`、`quiz`、`result`、`review`、`knowledge`、`knowledgeRun`、`terms`、`termRun`、`search`、`settings`、`licenses`、`agreement`、`feedback`、`bankUpdate`，加上首次启动的两步引导页、右侧抽屉、题目面板 Sheet、重命名/确认/导入对话框与 Toast。
- 业务逻辑与数据契约沿用网页版：`localStorage['junli_web_v1']`、`formatVersion=1` 备份互通、hash 路由、四种练习模式、考试 100 题 / 30 分钟、错题本、自动翻页、存档卡片可配字段、覆盖/融合导入导出、FormSubmit 反馈与题库勘误/新增。
- 交互已按 Android 端手势对齐并通过真实点击/拖拽/长按与系统返回验证：选项、Switch、滑块、存档卡片左滑与长按菜单、逐级返回手势均正常（详见「交互修复与移动端手势」）。
- 代价：构建链路从「零构建静态站点」变成 Gradle + Kotlin/Wasm + 上游源码镜像；未裁剪产物 **23.9 MB**（核心加载约 18.6 MB），生产版约 **1.3 MB**（约 14 倍）。上游 Web/Wasm 目标仍为 Alpha，API 与构建稳定性无承诺。

## 环境要求（已实测）

- **JDK 21+**：上游 `docs/zh_CN/guide/web.md` 明确要求 JDK 21；本机用 Android Studio 自带 JDK 25（`C:\Program Files\Android\Android Studio\jbr`）构建成功。系统默认 JDK 17 不可用。
- Gradle 9.3.0（wrapper 已附带，`distributionUrl` 用腾讯云镜像）
- Kotlin 2.3.21 / Compose Multiplatform 1.12.2
- 首次构建自动下载 Node.js、Yarn、Binaryen、Skiko Wasm 运行时；完整全量编译约 3–5 分钟，增量约 3 分钟

## 构建与本地预览

```bash
# 1. 浅克隆上游源码（gitignore 掉，不提交）
git clone --depth 1 https://github.com/feice11/mochi-compose.git upstream
# 在 upstream/gradle.properties 追加 mochi.web=true（并设 IME_MLKIT=false 以适配 Web 构建；upstream/ 被忽略）

# 2. 使用 JDK 21+ 编译
JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" ./gradlew :app:wasmJsBrowserDistribution

# 3. 部署到仓库根目录并生成 sw.js（清理旧 wasm / 旧资源，自动计算缓存版本）
node deploy.mjs

# 4. 本地预览（不可 file:// 打开）
python -m http.server 8766 --directory ../..
# 打开 http://127.0.0.1:8766/#/practice
```

`settings.gradle.kts` 用 `includeBuild("upstream")` + `dependencySubstitution` 把 `ui.feice.mochi:mochi-compose-web` 映射到上游 `:web:mochi-compose`，不修改上游源码；Maven Central 的 `0.8.1` 只有 Android 与 desktop JVM 变体，没有 wasmJs 产物。

## 实测产物体积

| 文件 | 大小 | 说明 |
|---|---|---|
| `skiko.wasm` | 8.25 MiB | Skia 图形运行时（Compose Multiplatform Wasm 固定成本） |
| `app.<hash>.wasm` | 6.11 MiB | 应用代码 + 全部 Mochi 组件（含滑动/长按手势） |
| `app.js` | 520 KiB | JS 胶水 + `@js-joda/core` |
| `mochi-resources/font/noto_sans_common.ttf` | 1.66 MiB | 常用汉字子集 |
| `mochi-resources/files/font/noto_sans.ttf` | 887 KiB | 可变字重基础字体 |
| `mochi-resources/mochi-icons/*` | 952 KiB | Lucide 图标索引 |
| `data/questions.json` 等 | 456 KiB | 直接复用生产版题库 |
| 其余示例资源/源码映射 | ~5.4 MiB | 可裁剪（serif/mono/示例图片/app.js.map） |

- 当前未裁剪总计 **23.9 MB**；裁剪冗余后约 **18.6 MB**，生产版为 **1.3 MB**（约 14 倍）。
- 字体覆盖：题库 + 知识点 + 名词共 1648 个不同字符，自带两款 Noto 字体覆盖 1642 个，缺 `Ⅱ ① ② ③ ④ 䜣`（6 个，需补字形或回退字体）。

## 页面与组件对齐表（对照 Android 端）

| 路由 | Android 页面 | 主要 Mochi 组件 |
|---|---|---|
| `practice` | `PracticeScreen` | `MochiLargeTitleScaffold` / `MochiListSection` / `MochiListRow` |
| `mode` | `ModeSavesScreen` | `MochiCompactTitleScaffold` / `MochiButton` / `MochiSwipeRow` / `MochiContextMenu` / 进度条 |
| `quiz` | `QuizScreen` | `MochiCompactTitleScaffold` / `MochiProgressBar` / `MochiSurface` 选项卡 / `MochiSheet` 题目面板（宽屏 ≥768dp 停靠右侧） |
| `result` | `ResultScreen` | `MochiProgressRing` / `MochiListSection` / `MochiButton` |
| `review` | `ReviewScreen` | 只读选项卡 / `MochiSheet` 题目面板（宽屏 ≥768dp 停靠右侧） |
| `knowledge`, `terms` | `KnowledgeListScreen`, `TermListScreen` | `MochiLargeTitleScaffold` / `MochiSwipeRow` / `MochiContextMenu` |
| `knowledgeRun`, `termRun` | `KnowledgeScreen`, `TermScreen` | `MochiCompactTitleScaffold` / `MochiProgressBar` / `MochiButton` |
| `search` | `SearchScreen` | `MochiTextField` / `MochiChip` / `MochiListSection` |
| `settings` | `SettingsScreen` | `MochiSwitch` / 滑块 / `MochiTextField` / `MochiDialog` |
| `licenses`, `agreement`, `feedback`, `bankUpdate` | `MoreScreens`, `SupportScreens` | `MochiTextField` / `MochiButton` / `MochiDialog` |

根导航对齐 Android `QuizApp.kt`：`MochiTabScaffold` + `MochiTabBarDefaults.iconOnlyBehavior(selectedLabelOnly = true)`，3 个主标签（刷题/速记/名词）。网页端不恢复 Android 专属的启动检查更新弹窗；仅在 Android UA 的抽屉菜单中提供「下载Android端」入口（见「上线方案」）。

## 已验证 / 发现的坑

1. **中文渲染必须自带字体**：上游注释写明"网页画布读不到系统字体，必须自带"。已按上游做法注册 `noto_sans` 可变字体（400/500/600/700 + `FontVariation`）并加载 `noto_sans_common.ttf` 预加载常用字；Chrome 无头模式已确认中文题干、选项正常显示。
2. **Wasm JS interop 需显式转换**：`fetch(...).text().await<String>()` 会抛 `RuntimeError: illegal cast`，必须 `await<JsString>().toString()` 并加 `@OptIn(ExperimentalWasmJsInterop::class)`；`js(code)` 必须位于顶层单表达式函数或属性初始化器中；`kotlin.js.Date` / `kotlin.js.Math` / `String.format` 在 Wasm 下不可用，改用 JS 顶层函数与 `Text.oneDecimal()`。
3. **`MochiListRow` 标题单行截断**：源码硬编码 `maxLines = 1`，而题干常超过一行；题目页按 Android 端做法用多行 `Text(q.stem)` + `MochiSurface` 自定义 `OptionCard`。
4. **浏览器原生能力要重做**：导入/导出文件、FormSubmit 附件上传、localStorage 存档、hash 路由与 PWA Service Worker 均需浏览器侧 interop 适配（`MochiViewport` 自带 history/popstate 返回守卫，需与现有 hash 路由协调）。
5. **`JsonPrimitive` 扩展名冲突**：自定义 `boolOrNull()` 与 `kotlinx.serialization.json` 内置同名属性冲突，必须改用 `asBoolOrNull()` / `asIntOrNull()` 等独立命名。
6. **`AppState` 重组被跳过**：`Store.commit()` 用 `state = state.copy()`，而 data class 无参 `copy()` 结构相等，Compose 默认 `structuralEqualityPolicy` 会跳过重组；必须用 `mutableStateOf(loadAppState(), policy = neverEqualPolicy())`。否则只有模拟考试因倒计时每 200ms 改状态而被动重组，其余页面选项/开关/滑块全部「点了没反应」。
7. **返回手势与 hash 路由冲突**：上游 `MochiViewport.BrowserBackEffect` 的 `pushHistory()`/`popHistory()` 会撤回刚跳转的 hash；已在 `index.html` 屏蔽并改为单文档守卫，按 Android `BackHandler` 逐级返回，到主标签页再退出。移动端 viewport 也对齐上游示例（`viewport-fit=cover`、`interactive-widget=resizes-content`、`overscroll-behavior:none`）。
8. **构建依赖上游内部脚本**：`:web:mochi-compose` 通过 Gradle `Sync` 镜像上游各模块源码并过滤替换，不是稳定发布产物；上游升级可能破坏构建。
9. **无构建步骤优势丢失**：GitHub Pages 不能直接跑 Gradle，需把编译出的 Wasm/JS/字体二进制提交进仓库，每次发版先本地构建。

## 交互修复与移动端手势（本轮）

用户反馈「除模拟考试外选项按不了、滑块数值变但不响应、Switch 点按后要刷新才变、存档卡片三个点无反应且菜单项全部无效、手机端手势要与 Android 对齐」。逐项定位与修复：

| 现象 | 根因 | 修复 |
|---|---|---|
| 选项 / Switch / 滑块 / 弹窗菜单点了没反应，只有模拟考试能点 | `Store.commit()` 用 `state = state.copy()`；`AppState` 是 data class，无参 `copy()` 结构相等，Compose 默认 `structuralEqualityPolicy` 跳过重组。模拟考试因倒计时每 200ms 改 `examRemain` 被动重组 | `mutableStateOf(loadAppState(), policy = neverEqualPolicy())` |
| 存档卡片「三个点」无反应、菜单项无效 | 网页版原实现把图标按钮塞在 `MochiListRow.trailing`，Wasm 下点击区域被行点击吞掉；且菜单回调同样受重组问题影响 | 按 Android `ModeSavesScreen` / `KnowledgeListScreen` / `TermListScreen` 改为 `MochiSwipeRow`（左滑露出删除/置顶）+ `MochiContextMenu`（长按弹出重命名/置顶/删除），统一 `SwipeSaveRow` |
| 手机端手势与 Android 不一致 | 缺少移动端 viewport / touch 配置；Compose `BackHandler` 在 Wasm 下未挂到 `popstate`；上游 `MochiViewport.BrowserBackEffect` 的 `pushHistory()`/`popHistory()` 会撤回刚跳转的 hash | `index.html` 对齐上游示例（`viewport-fit=cover`、`interactive-widget=resizes-content`、`overscroll-behavior:none`、`touch-action:none`）；屏蔽上游 history 钩子，改由页面级 `popstate` 守卫按 Android `BackHandler` 逐级退页，到主标签页才退出网页；`navigate()` 改用 `replaceState` 并派发 `hashchange` |

验证方式：Chrome DevTools Protocol 真实点击 / 拖拽 / 长按与浏览器原生历史回退（无头 Chrome 430×900 手机视口），非静态截图。已确认：选项选中→提交写入 `answers`、Switch 切换即时生效、滑块拖拽改变 `autoAdvanceSeconds` 且 UI 同步、左滑露出操作项、长按弹出菜单且「置顶」落盘、从 `quiz` 连续回退依次到 `mode`→`practice`、无控制台异常。

## 上线方案：新版全站 + 旧版完整保留（2026-12-28）

- **新版位于仓库根目录**：`index.html`、`app.js`、`*.wasm`、`mochi-resources/`、`composeResources/`、`manifest.webmanifest`，由 `:app:wasmJsBrowserDistribution` 产物直接部署；`data/`、`assets/` 与旧版共用。GitHub Pages 根地址默认打开新版。
- **旧版完整保留在 `legacy/`**：`index.html`、`app.js`、`js/core.js`、`styles.css`、`sw.js`、`manifest.webmanifest`、`assets/`、`data/` 全部按原相对路径放好，原逻辑一行未改；只在抽屉菜单末尾加一行「切换新版」（`location.href = '../' + (location.hash || '#/practice')`），并保留 hash 路由。旧版 Service Worker 在 `./legacy/` 作用域内独立注册，离线能力不受影响。
- **双向切换**：新版抽屉菜单「切回旧版」跳 `./legacy/` + 当前 hash；旧版抽屉「切换新版」跳 `../` + 当前 hash；两版共用同源 `localStorage['junli_web_v1']`，数据无缝。
- **根作用域旧缓存清理**：新版入口仅在检测到根作用域仍有旧版 Service Worker 注册时注销它并清一次 `junli-web*` 缓存；旧版在 `./legacy/` 的缓存不会被误删。
- **Android 端下载入口**：新版抽屉在 `navigator.userAgent` 含 `Android` 时显示「下载Android端」，否则不显示。逻辑照搬 Android `UpdateChecker.kt`：请求 Gitee `surinchi/junli-quiz-releases` 发行版列表，跳过 `prerelease`，取版本号最大的 `.apk` 附件并跳转下载；失败则打开 Gitee 发布页并提示。已实测拿到 `v1.20` / `军理刷题-1.20.apk` 并触发浏览器下载（Chrome DevTools Protocol 捕获 `Page.downloadWillBegin`，建议文件名一致；直链 302 后 200，`Content-Length` 10.8MB）。
- **全站文案对齐旧版**：菜单项、页面标题（刷题/速记/名词/设置/题库勘误/新增/反馈/开源软件许可/用户协议/搜索）、按钮（新练习/新考试/新速记/新名词/查看题目与答案/再来一次/返回存档/已记住/显示解释/下一个/返回列表/添加附件/发送…）、空态、结果页评语与统计行、交卷确认、导入说明、引导页与协议正文均按 `legacy/app.js` 对齐；`MochiTextField` 不再传 `maxLength`（其内置字数条在旧版不存在），搜索 / 反馈 / 题库勘误/新增的字数提示改为旧版样式的单独一行，仅在旧版有的位置显示。
- **语言标签兜底**：少数浏览器 / WebView 的 `navigator.languages` 可能含非法标签（如 `zh;q=0.9`），Compose 用 `new Intl.Locale(tag)` 解析会抛 `RangeError` 白屏；`index.html` 在启动前过滤非法标签并兜底 `zh-CN`。
- **复查修正（对照旧版逐项核对）**：
  - 无效/已删除存档路由：`quiz`/`result`/`review`/`knowledgeRun`/`termRun` 缺失存档时按旧版跳回上级或主页面，不再白屏；已完成的刷题存档在 `quiz` 路由自动跳结果页，过期考试自动交卷。
  - 题目回顾进入时定位到作答页最后停留的题号（`save.index`），与旧版一致。
  - 知识点「跳过」在无下一条时不再把 `currentId` 置空导致误判「全部记住了」。
  - 搜索页每次进入重置分类为「全部」；名词解释退出再进入会重新收起解释。
  - 题库勘误/新增页每次进入清空上次附件；附件按旧版规则去重、超额提示「最多添加 5 个附件」，提交时按当前列表上传（移除的附件不会再被带上），仅在有附件时提交「附件数量」。
  - 设置页存档分组说明文案改为旧版「删除后无法恢复。」。
  - 输入弹窗（重命名 / 精确输入）自动聚焦并全选，说明文案只显示一次；小数统一用 JS `toFixed(1)` / `Math.round(x*10)/10`，与旧版数值显示一致。
  - 备份解析补全与旧版一致的中文校验错误提示（非法 JSON、非对象、版本、字段类型、缺失 ID/时间等）。
  - 换页时关闭抽屉 / 题目面板并清理名词展开状态，行为对齐旧版 `cleanupScreen()`。
  - 返回手势守卫改为按 `history.state` 区分「返回手势」与「真实 hash 跳转」：手动修改地址栏 hash、`location.hash` 赋值或锚点不再被误判成返回上一级。
  - 输入弹窗改用应用内自定义单行输入框（`BasicTextField`）：打开自动聚焦并全选、回车提交、校验失败时才显示错误且不关闭弹窗，与旧版 `inputDialog` 行为一致。

## 页面动效与搜索页全量结果（2026-12-28 补充）

- **页面切换动效（对齐 Android `QuizApp.kt`）**：`Main.kt` 用 `AnimatedContent(targetState = 二级路由或 null)` 包裹根骨架与二级页面，`transitionSpec` 与 Android 一致：
  - 进入更深层级 / 同级前进（`detailDepth(target) >= detailDepth(initial)`）：新页从右侧整屏推入 + 淡入，旧页向左退 1/3 屏 + 淡出；
  - 返回：新页从左侧 1/3 屏处推入 + 淡入，旧页向右整屏退出 + 淡出；
  - 层级映射与 Android `detailDepth()` 相同：`mode`=1，`quiz`/`result`=2，`review`=3，`knowledgeRun`/`termRun`/`search`/`settings`/`licenses`/`agreement`/`feedback`/`bankUpdate`=1，一级标签=0。
  - 一级标签共用 `target = null`，切换标签仍由 `MochiTabScaffold` 自带页面过渡；新增 `lastRootTab` 记忆上次一级标签（对齐 Android），从「速记 / 名词」进设置再返回时不会先跳回「刷题」再切回来。
- **抽屉菜单动效（对齐 Android `MenuDrawer`）**：遮罩 `fadeIn/fadeOut`，面板 `slideInHorizontally { it } + fadeIn()` / `slideOutHorizontally { it } + fadeOut()`；不再 `if (!Store.drawerOpen) return` 直接卸载，关闭后可正常走完动画。遮罩与面板不再用全屏 `Box.clickable` 包裹，关闭状态下不拦截页面点击（已实测关闭抽屉后立即点击底层列表可正常进入）。
- **Toast 动效（对齐旧版 Web）**：`AnimatedVisibility` + 180ms 淡入淡出与 12dp 上滑/下滑；退场期间保留最后一条文案，文字不会先消失。
- **对话框收起动效**：`DialogHost` 不再在 `Store.dialog == null` 时直接 `return`，而是保留上一份 `DialogSpec` 并把 `visible = spec != null` 传给 `MochiDialog`，由 Mochi 自带的 `Pop` / `Settle` 动画完整播完收起过程；重新打开时正常再次出现（实测连续 打开→取消→再打开→取消 正常）。
- **启动占位淡出**：`index.html` 的 `#boot` 置于画布上层（`z-index:10; pointer-events:none`），检测到 canvas 挂载后 200ms 淡出再移除，避免启动完成瞬间生硬切换。
- **搜索页全量展示（取消截断）**：`SearchScreen` 从 `MochiCompactTitleScaffold + MochiListSection` 改为 `MochiLazyCompactTitleScaffold + mochiListSection`（懒加载，只创建屏幕附近的行），并移除题目 `take(40)`、存档 `take(20)` 与「（显示前 40 条）」提示。选择任一分类 chip（如「题目」）都会展示该分类下全部匹配结果，不论多少条；实测搜索「的」命中 891 题，标题显示「题目 · 891」，一路滚动可到达最后一条、无卡顿或控制台异常，切到「刷题 0」显示分类空态、切回「题目」恢复全部结果。
- **验证**：无头 Chrome 手机视口（526×800）下用 CDP 抓取过渡中间帧：进入/返回侧推、抽屉滑入/滑出、Toast 淡入淡出、对话框放大/淡入与收起均生效；返回手势 `quiz → mode → practice` 仍逐级退页；既有回归脚本（无效存档路由、已完成自动进结果页、Android UA 下载入口等）全部通过，控制台无异常。产物更新为 `94228c876632628b4d25.wasm`（6.48 MiB）+ `658820f72b4617efb380.wasm`。

## 题目面板滑动修复、宽屏停靠布局与开源许可更新（2026-12-28 补充）

- **题目面板无法滑动（修复）**：旧实现用普通 `Column` 手工拼 5 列网格且没有滚动容器，题目多于一屏时完全滑不动。现改为与 Android `QuestionPanelContent` 一致的 `LazyVerticalGrid(GridCells.Fixed(5))` + `rememberLazyGridState` 懒加载，打开面板时定位到当前题（`scrollToItem`）；手机端 Sheet 与宽屏停靠面板共用 `QuestionPanelBody`。
- **宽屏停靠题目面板**：答题页（`QuizScreen`）与回顾页（`ReviewScreen`）用 `BoxWithConstraints` 判断宽度，**≥ 768dp**（平板竖屏以上 / 桌面窗口）时题目面板直接停靠在答题区右侧，不再弹底部 Sheet：
  - 面板宽度 320dp（≥ 1120dp 时 360dp），左侧答题区宽度平滑过渡（`animateDpAsState` 260ms），面板以 `slideInHorizontally + fadeIn` 滑入；
  - 面板右上角「关闭」按钮或顶栏「题目」按钮都可收起 / 重新展开；收起时答题区平滑铺满整宽；偏好写入独立 `localStorage['junli_web_dock_panel']`（不进入 `junli_web_v1` 备份数据契约），刷新后保留；
  - 停靠面板不会自动关闭：连续切题走出面板可视区时自动滚动跟随当前题（`animateScrollToItem`），点面板题号跳题后保持打开；滚动只由一个 `LaunchedEffect(visible, currentIndex)` 驱动，避免 `scrollToItem` 与 `animateScrollToItem` 并发；
  - 底部操作栏在宽屏下限宽 640dp 居中，与正文列宽对齐，不再随窗口拉满；
  - 窄屏（< 768dp）保持原底部 `MochiSheet` 行为不变。
- **跨断点缩放修复**：底部题目 Sheet 始终保留在组合中（宽屏时仅隐藏），`LaunchedEffect(wide)` 负责收起；避免窗口从窄屏拉到宽屏时直接卸载正在动画的 `MochiSheet` 触发 `IllegalArgumentException: RootNodeOwner is already disposed`。
- **开源许可页更新**：按新版实际使用的组件重写 `LicensesScreen`：Mochi Compose、Compose Multiplatform、Kotlin / kotlinx 基础库、Kyant Backdrop / Capsule、Skiko、Skia（BSD-3-Clause）、Lucide Icons（ISC）、Noto Sans（SIL OFL 1.1），另列「题库与内容」来源与 Apache License 2.0 链接；移除「纯静态 HTML / CSS / JavaScript，不使用第三方 JavaScript 库」的旧描述；许可名称放在副标题，避免手机上标题被行尾文字挤到截断。
- **验证**：无头 Chrome 在 430×900 手机视口、768×1024 平板、1280×800 桌面视口用 CDP 实测：手机 Sheet 触摸上滑可从第 1 题滚到第 120 题、点第 120 题跳转且重开面板定位到当前题；窄屏 Sheet 打开时直接拉宽到 1280 无异常并切换到停靠面板；桌面面板鼠标滚轮可滚动、关闭/重开正常、刷新后保持关闭偏好、面板点题保持打开、连点 25 次下一题时面板自动跟随到第 114 题并高亮；768dp 停靠、767dp 回到底部 Sheet；回顾页宽屏同样停靠并可滚动；开源许可页桌面 / 390×844 手机均无截断；全程 0 控制台异常。产物更新为 `93d8632bdd7004111304.wasm`（6.56 MiB）+ `658820f72b4617efb380.wasm`。

## 加载性能优化与 Service Worker（2026-12-28 补充）

问题：新版首屏需下载约 18 MiB（gzip 后约 7.1 MiB），且 wasm 下载完成前不会开始拉字体/题库；根目录新版又注销了 Service Worker，每次打开都要重新走网络。实测 4G（10 Mbps / 60 ms RTT）下首次可交互约 7.3 秒。

- **资源裁剪**：`app/build.gradle.kts` 只打包运行时真正用到的文件——两款字体子集、`lucide.txt` + `lucide-aliases.txt`、题库 JSON 与两份许可文本；上游示例里的 serif/mono/doto 字体、示例照片、头像、图标搜索目录不再进入产物（部署产物 23.5 MB → 19.2 MB；`mochi-resources/` 5.0 MB → 1.9 MB）。
- **字体子集化**：新增 `tools/subset_fonts.py`（需 `pip install fonttools`），按「题库/知识点/名词 + Kotlin 界面文案 + ASCII/常用标点 + GB2312 一级汉字」生成两款 Noto Sans 子集并提交到 `fonts/`：`noto_sans_common.ttf` 1.66 MB → 667 KB、`noto_sans.ttf` 887 KB → 799 KB；gzip 后字体合计 1.64 MB → 0.97 MB，保留全部 GB2312 常用字覆盖（搜索、重命名、反馈输入不缺字）。改题库或界面文案后重跑脚本即可；两款原始字体都缺的字符仍为 `Ⅱ ① ② ③ ④ 䜣`（脚本会打印缺字清单）。
- **去掉 `MochiLucide.preload()`**：应用不使用图标目录搜索，不再预加载 `lucide-index.txt` / `lucide-zh.txt`（省 108 KB gzip）；图标在首次绘制时由 `lucide.txt` 懒解析，显示效果不变。
- **首屏并行下载**：`index.html` 解析时即发起字体、图标与三份题库 JSON 的 `fetch`，并临时包装 `window.fetch`，Kotlin 侧（`preloadWebResources` / `loadBank`）再次请求同一 URL 时直接复用这些 Promise，不会重复下载；`loadBank()` 改为三个 JSON 并发拉取。资源请求不再等 wasm 下载完才开始。
- **Service Worker（恢复离线 / PWA）**：`sw.template.js` + `deploy.mjs` 生成根目录 `sw.js`，缓存名带预缓存文件内容哈希（`junli-wasm-<hash>`）：
  - 安装：预缓存构建产物、字体、图标、题库、manifest 与图标；用默认缓存模式，首次访问刚下载过的文件直接命中 HTTP 缓存，不重复下载（本地请求日志确认 SW 安装只补拉了页面未请求的 4 个文件）。
  - 导航请求：缓存优先（离线可用）；缓存被外部清理时回源并补回入口页。
  - 题库 JSON：stale-while-revalidate，先用缓存立即响应，后台拉新写回，题库更新后下次打开生效。
  - 其它同源静态资源：缓存优先，未命中回源并回填；`/legacy/` 完全不拦截（旧版 SW 仍独立工作）；带 `?nosw` 的页面绕过 SW，便于调试。
  - 注册时机：启动占位淡出后 1.5 秒（不抢首屏带宽）。`index.html` 的启动占位改为 `#mochi` 的兄弟节点，并用穿透 Shadow DOM 的轮询检测画布挂载（画布在 Mochi 容器的 Shadow DOM 内，原来的 `MutationObserver + querySelector('canvas')` 实际从未命中，占位是被 Skiko 清空容器时直接移除的）。
  - 更新：`deploy.mjs` 每次部署按预缓存内容重算哈希并重写 `sw.js`；浏览器检测到 `sw.js` 变化后后台安装新缓存并清理旧的 `junli-wasm-*` 缓存（不动旧版 `junli-web-*`），下次打开即新版本。已实测「旧 SW 缓存旧入口 → 后台装新 SW → 再刷新拿到新入口」。
  - 已知限制：访问旧版 `/legacy/` 时，旧版 SW 激活会按旧逻辑清空所有其它缓存；回到新版后首次打开会走网络并自动回填缓存（实测回填 13 项，再刷新恢复秒开）。1.20 起已把 `legacy/sw.js` 的清理范围限制为 `junli-web-*`（缓存版本升至 `junli-web-v7`），两版缓存不再互删（实测同时保留 `junli-wasm-*` 与 `junli-web-v7`）。
- **部署脚本**：`deploy.mjs` 把 `app/build/dist/wasmJs/productionExecutable` 的 `index.html`、`app.js`、`app.js.LICENSE.txt`、`*.wasm`、`mochi-resources/` 同步到仓库根目录（清理旧 wasm 与不再存在的资源文件），并生成 `sw.js`；不触碰 `data/`、`assets/`、`legacy/`、`manifest.webmanifest`。`app.js.map` 不会部署。
- **实测（无头 Chrome，430×900，本地服务器模拟 GitHub Pages 的 gzip + max-age=600 + ETag，新旧版本交替各测两次）**：
  - 4G（10 Mbps / 60 ms RTT）：首屏可交互 7.1–7.3 s → 6.1–6.5 s（传输 7.13 MiB → 6.18 MiB gzip）；同一浏览器二次打开 0.24–0.58 s；离线刷新 0.16–0.54 s。
  - Wi-Fi（40 Mbps / 40 ms RTT）：2.78–2.82 s → 2.39–2.49 s。
  - 3G（1.6 Mbps / 150 ms RTT）：首次约 34 s（主要受 5.4 MiB wasm 传输限制），二次打开约 0.46 s。
  - 所有路由（practice / mode / quiz / result / review / knowledge / terms / search / settings / licenses / agreement / feedback / bankUpdate）截图与中文字体、图标渲染正常、无控制台报错；错题本 → 新练习 → 答题页点击流程正常；`legacy/` 页面与旧版 SW 正常。

## 1.20 功能更新（2026-12-28 补充）

新版与旧版 `legacy/` 同步实现以下 6 项改动（共用 `localStorage['junli_web_v1']`，两版行为一致）：

- **取消二次确认**：`Settings.instantSubmit`（默认 `false`，进入备份 JSON）。开启后非考试模式答题页不再渲染「提交」按钮，选中选项即提交并立即显示对错反馈；答对时仍按「答对后自动下一题」设置自动跳题。新版 `Store.selectOption()` / 旧版 `chooseOption()` 在保存答案后若 `instantSubmit` 直接走 `submitCurrentAnswer()`；答题页显示提示「已开启「取消二次确认」，选中答案即提交。」。设置页「答题设置」末尾新增开关行（副标题「开启后选中答案即提交」）。
- **默认进入旧版**：设置页新增「启动」分组 →「默认进入旧版」开关（两版都有），读写 `localStorage['junli_default_version']`（`"legacy"` / `"new"`，不进备份），切换时 toast 提示。开启后从根地址访问会直接跳 `./legacy/` 并保留当前 hash。
- **入站检测**：`index.html` `<head>` 最前部内联脚本：① 若 `junli_default_version === 'legacy'` 且无 `?force=new` / `?nosw` → `location.replace('./legacy/' + hash)`；② 否则用 `WebAssembly.validate()` 校验一段最小的 Wasm GC 模块（struct + 返回 `(ref null any)`），不支持则跳 `./legacy/?fallback=1` + hash，旧版 `init()` 检测到 `fallback=1` 后 toast「当前浏览器不支持新版，已自动切换到旧版」。跳转时设置 `window.__junliRedirecting` 并隐藏页面，后续 early-fetch、SW 注册、返回守卫与 `app.js` 动态加载脚本都会直接 return，不会白白下载 wasm；旧版抽屉「切换新版」跳 `../?force=new` + hash 强制进入新版。
- **题库更新 → 题库勘误/新增**：两版抽屉菜单项、页面标题、字段标签「勘误/新增说明」、按钮「发送勘误/新增」、成功文案「已发送，谢谢你的勘误/新增。」、FormSubmit `_subject` /「类型」字段（网页题库勘误/新增）、用户协议第四条同步改名。
- **抽屉底部作者/贡献者展示框**：新版 `AuthorsBox` / 旧版 `.authors-box` 固定在抽屉底部（菜单区独立滚动）。左「作者」+ SurinChi 圆形头像（`avatar.png`），点击新标签打开 `https://surinchi.github.io`；右「贡献者」+ 春离安然～ 圆形头像（`chunli.jpg`），点击无动作。新版头像在抽屉首次打开时用 `LaunchedEffect(Store.drawerOpen)` 解码加载，不占首屏；构建时由 `wasmJsProcessResources` 把 `assets/avatar.png`、`assets/chunli.jpg` 复制到 `mochi-resources/files/avatars/`（同时进入 SW 预缓存），旧版直接用 `legacy/assets/` 下的同名文件。
- **重要更新公告**：`APP_VERSION` 升至 `1.20`，`localStorage['junli_announcement_seen']` 记录已读版本。已完成引导且未看过当前版本时，进入即弹「重要更新」对话框：第 1 项「取消二次确认」右侧内联 `MochiSwitch` / 复选框开关，可直接打开并立即持久化，下方小字「开启后答题不再展示“提交”，选中答案即提交。关闭此公告后，可以在设置中随时调整。」；第 2 项「优化加载策略」+「让加载网页的速度得到火箭般的提升。」；点「知道了」写入已读版本并关闭，引导页完成时也会写入当前版本（新用户不会一进来就被公告打扰）。
- **旧版 SW 清理范围**：`legacy/sw.js` 缓存名 `junli-web-v7`，`activate` 只清理 `junli-web-*` 旧缓存，不再误删新版 `junli-wasm-*` 缓存。

验证（无头 Chrome 430×900 手机视口 + CDP）：新版公告弹窗显示 / 内联开关写盘 / 知道了后不再弹；设置页两个新开关；即时提交无「提交」按钮、点错立即判错、点对 0.7s 自动跳题；抽屉展示框头像加载、点作者打开 `https://surinchi.github.io`、点贡献者无动作；`junli_default_version=legacy` 跳 `./legacy/#/knowledge` 且不请求根 `app.js` / wasm；`WebAssembly.validate` 置 false 跳 `./legacy/?fallback=1#/terms` 并显示提示 toast；`?force=new` 与 `?nosw` 正常进入新版；旧版公告、抽屉、切换新版跳 `../?force=new`、设置开关、即时提交、勘误/新增文案全部通过；新版 SW 20 项预缓存与旧版 `junli-web-v7` 14 项预缓存共存、离线刷新可启动、无控制台异常。字体子集重跑后无新增缺字（仍为 `Ⅱ ① ② ③ ④ 䜣 ￥`），产物哈希未变（`de0887ddee37189a99b8.wasm` + `658820f72b4617efb380.wasm`，缓存名 `junli-wasm-2d52e26a33`）。

## 1.21 更新（2026-12-28 补充）

- **优化查找策略**（新版 `SearchScreen` 与旧版 `updateSearchResults()` 同步）：
  - 题目匹配：题干、选项以及 `answers` 对应的正确答案选项文本包含关键词都会列出（修复关键词只在答案里时搜不到的问题）。
  - 知识点匹配：新增按 `knowledge` 条目 `content` / `chapter` 匹配，搜索结果「知识点」分类中列出匹配条目（摘要 + 章节 · 第 N 条），点击弹窗显示完整内容；旧版最多显示前 40 条，新版懒加载全量展示。原「知识点存档」匹配保留。
  - 名词匹配：新增按 `terms` 条目 `term` / `definition` 匹配，搜索结果「名词」分类中列出匹配条目（术语 + 释义摘要），点击弹窗显示完整术语与释义；旧版最多显示前 40 条，新版全量展示。原「名词存档」匹配保留。
  - 搜索框占位符与空态文案更新为「搜索题目、答案、存档、知识点、名词」/「可以搜索题目、答案、存档、知识点和名词。」。
- **重要更新公告**：`APP_VERSION` 升至 `1.21`（两版），公告保留原第 1 项「取消二次确认」（内联开关）与第 2 项「优化加载策略」，新增第 3 项「支持切换旧版网站」（旧版为「支持切换新版网站」）与第 4 项「优化查找策略」；新版内容区改用 `MochiDialogScrollContent` 包裹，小屏可滚动；旧版 `.dialog-body` 加 `max-height: 60dvh; overflow-y: auto`。已读 `1.20` 的用户升级后会再次看到本次公告。
- **旧版 SW**：`legacy/sw.js` 缓存名升至 `junli-web-v8`，清理范围仍只限 `junli-web-*`。
- 字体子集已重跑（`noto_sans_common.ttf` 2153 字符 / 667 KB，`noto_sans.ttf` 1765 字符 / 799 KB；仍缺 `Ⅱ ① ② ③ ④ 䜣 ￥`），新版重新构建部署：wasm `8bffe053a653aa5bd245.wasm` + `658820f72b4617efb380.wasm`，SW 缓存名 `junli-wasm-e985f36a0c`（20 项预缓存；随后因旧版本升级修复换为 `junli-wasm-d966aa8755`）。
- 实测（无头 Chrome 430×900）：新版/旧版 4 项公告显示、知道了写 `1.21` 且刷新不再弹；搜索「马神甫事件」（仅正确答案命中）两版均列出题目 2 条；「武装颠覆」两版均列出题目 1 / 知识点 2 / 名词解释 1，点击知识点与名词条目弹窗内容完整；「国防」两版均出现知识点与名词结果；旧版 chip 分类过滤正常；无控制台报错。

## 与生产版的关系

- 题库 JSON 与备份格式（`formatVersion=1`）继续复用根目录 `data/` 与 `localStorage['junli_web_v1']`。
- 生产版旧文件已移至 `legacy/`，根目录由新版接管。


## 1.21 修复（2026-12-28 晚）

- **旧版本设备升级后打不开**：根因是 `sw.template.js` 安装预缓存时 `fetch(url)` 走默认 HTTP 缓存；旧版 SW 升级时 GitHub Pages 的 `Cache-Control: max-age=600` 让新 SW 把旧 `app.js`（引用已删除的旧 wasm，如 `de0887ddee37189a99b8.wasm`）缓存进新 SW，10 分钟后重新进入请求旧 wasm 404，页面卡在「正在加载题库…」。修复：预缓存中非 wasm 文件（`index.html`、`app.js`、字体、题库、图标等）改用 `fetch(url, { cache: 'no-store' })` 强制拉最新版；带哈希的 wasm 仍复用 HTTP 缓存。`deploy.mjs` 的缓存名哈希加入 `sw.template.js` 内容，模板策略变化也会换新缓存名。已坏用户发布后重新进入（首次安装新 SW、再次进入生效）即可自动恢复。
- **启动兜底**（`index.html`）：8 秒未就绪提示网络较慢；20 秒或资源加载失败时显示「重新加载 / 先用旧版」按钮；SW 兜底注册从 15 秒延到 60 秒，避免与首屏 wasm 抢带宽。
- 本次只改入口页与 SW 模板/部署脚本，wasm 与字体未变；最终 SW 缓存名 `junli-wasm-d966aa8755`（20 项预缓存）。

## 1.21 加载优化（2026-12-28 深夜）

- **SW 预缓存改用 ETag 校验（`sw.template.js`）**：非 wasm 文件由 `cache: 'no-store'` 改为 `cache: 'no-cache'`。GitHub Pages 带 `ETag` / `Last-Modified`，首访时页面刚下载过的字体 / 题库 / `app.js` 只回 304，SW 安装不再重复下载整份文件（相比 `no-store` 首访少约 1.8MB gzip 流量）；旧 SW 升级时 HTTP 缓存里的旧 `app.js` ETag 不匹配会拿到 200 新内容，仍能避免旧 `app.js` 写入新缓存。
- **wasm 提前并行下载（`deploy.mjs` + `resources/index.html`）**：`deploy.mjs` 把本次构建的 wasm 文件名注入 `index.html` 的 `EARLY` 清单（`/*__EARLY_WASM__*/` 占位），wasm 从 HTML 解析阶段就开始下载，与 `app.js` 并行，不再等 `app.js` 解析完才发起。
- **精简预缓存（`deploy.mjs`）**：移除 `assets/icon-192.png`、`assets/icon-512.png`、`assets/apple-touch-icon.png`（页面运行不请求，仅安装 PWA 时由浏览器使用）和 `mochi-resources/files/avatars/*`（打开菜单抽屉时才用），预缓存 20 项 / 18.32MiB → 15 项 / 17.72MiB（gzip 约 5.96MiB）；头像等由 SW 运行时缓存按需缓存，离线首开抽屉头像降级为姓名首字。
- **未改动**：wasm 产物无调试/name 段，生产构建已是优化版；两款字体已是最小可用子集（题库 + 界面文案 + GB2312 一级字），本次不动。
- 实测（本地 `gzip-server` 模拟 Pages 的 gzip + ETag + `max-age=600`，无头 Chrome 430×900，10Mbps / 80ms）：冷启动 canvas 6.0s，wasm 请求在 HTML 后约 0.1s 即发起（此前需等 `app.js` 下载解析完，线上实测约晚 0.85s）；SW 安装阶段非 wasm 全部带 `If-None-Match` 返回 304、wasm 直接命中 HTTP 缓存，无整份重复下载；二次打开 0 网络请求、canvas 约 210ms；离线重开正常；1.20 旧站点 → 新站点同源升级后新 SW 缓存内 `app.js` 与当前产物一致；`?nosw` 模式正常。

## 1.22 同步 Android UI（2026-12-29）

- **全新应用图标**：取自 Android 1.22 的 `app/src/main/res/mipmap-xxxhdpi/ic_launcher.png`（书本、金星与红花，深绿底 `#1D2A15`），生成 `favicon.png` 64、`apple-touch-icon.png` 180、`icon-192.png` 192、`icon-512.png` 512，同步替换根目录 `assets/` 与 `legacy/assets/`；两版 `manifest.webmanifest` 的 `background_color` / `theme_color` 改为 `#1D2A15`，入口 `<meta name="theme-color">` 浅色 `#F7F5EE`（Android `window_background`）、深色 `#1D2A15`。
- **加载画面统一换用新图标**：新版 `resources/index.html` 的 `#boot` 与旧版 `legacy/index.html` 的 `.boot-avatar`（`legacy/styles.css`）均显示 `./assets/icon-192.png`（96×96、圆角 24px、柔和投影），配色按 Android 1.22 对齐，浅色米白 `#F7F5EE` / 深色墨绿 `#1D2A15`，兜底按钮用 `#2E5D4B`；新版 `deploy.mjs` 把 `assets/icon-192.png` 加入预缓存（离线重开也能显示启动图标），`legacy/sw.js` 缓存版本 `junli-web-v8` → `junli-web-v9`。
- **公告与版本号**：`APP_VERSION` 两版 1.21 → 1.22，公告第 2 项由「优化加载策略」改为「2. 全新应用图标」（对齐 Android 1.22 公告第 2 项）；其余网页版特有项（取消二次确认开关、切回/切换新版、优化查找策略）保留。Android 1.22 其余改动（动态题库、首次引导页索引、GitHub Issues 反馈入口）属安卓端专属，网页版无对应机制或已对齐，不改。
- 实测（本地 `gzip-server` + 无头 Chrome 430×900）：新旧版启动画面均正确显示新图标与米白/墨绿配色，图标 192×192 解码完成；两版 1.22 公告显示「2. 全新应用图标」；新版冷启动 canvas 6.09s / 6597KB，热启动 252ms / 0 网络请求，离线 246ms，无控制台错误；SW 安装时 `icon-192.png` 带 `If-None-Match` 校验，无重复下载。新版缓存名 `junli-wasm-75429427e3`（16 项 / 17.77MiB）。

## 1.22 题库云拉取更新（2026-12-29）

- **对齐 Android `BankRepository.kt`**：远端 `gitee.com/surinchi/junli-quiz-data` 的 `main` 分支（`version.json` + `data/questions.json` / `knowledge.json` / `terms.json`）。题库 JSON 含军事理论内容，Gitee raw 返回 451 且没有 CORS 头，因此浏览器统一走 Gitee OpenAPI `contents?ref=main`（base64，`Access-Control-Allow-Origin: *`），UTF-8 解码并去掉 BOM。
- **两版实现**：旧版 `legacy/js/bank.js`（`legacy/app.js` 接入，`legacy/sw.js` 预缓存与缓存名 `junli-web-v10`）；新版 `BankUpdater.kt`（`Platform.kt` `loadBank()`、`Main.kt`、`App.kt`、`Components.kt` `BankNoticeHost()`、`ScreensMore.kt` 接入）。两版共用 `localStorage` 键：`junli_bank_active_v1`（当前生效）、`junli_bank_staged_v1`（待生效）、`junli_bank_notice_v1`（待展示公告）、`junli_bank_check_at_v1`（检查冷却）。
- **生效流程**：启动时先 `promoteStagedBank()` 把完整 staged 提升为 active，再加载题库（优先读 active，否则退回静态 `data/*.json`）；随后后台静默检查 `version.json`，仅当版本更高时下载三份 JSON 并校验（非空、无重复 ID、必须包含当前全部题目/知识点/名词 ID，保护旧存档引用），写入 staged，**下次打开**才生效并弹「题库已更新」公告（重要更新公告优先，关闭后再展示）。设置页新增「题库静默更新」开关，关闭后不再检查下载；两版用户协议第 4 条同步更新。
- **Gitee 限流保护**：Gitee OpenAPI 匿名接口存在 WAF 频率限制（短时间密集请求会返回 `403 Forbidden (Rate Limit Exceeded)`），因此启动自动检查带 30 分钟冷却；手动从「永不更新」切回「静默更新」时跳过冷却。失败静默忽略，不影响题库加载。
- 实测（本地 CDP 拦截 Gitee API 返回真实 1.7 快照，无头 Chrome 430×900）：旧版首访后台暂存 1.7（1085 题），设置页显示当前 1.6 / 待生效 v1.7；下次打开提升 active 为 1.7 并弹「题库已更新」公告；新版与旧版共用 active、公告正常显示；答题记录保留；关闭开关后不再重新下载；离线打开正常；控制台无错误。新版缓存名 `junli-wasm-73440825b7`（16 项 / 17.80MiB）。
