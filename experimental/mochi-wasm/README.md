# 实验分支：Mochi Compose（Kotlin/Wasm）全量组件替换验证

> 本目录属于 `exp/mochi-wasm` 分支；2026-12-28 起新版已部署到仓库根目录全站，旧版完整保留在 `legacy/`（见文末「上线方案」）。
> 目标：**完整保留网页版原有功能与页面布局，仅把 UI 组件替换为 Mochi Compose，并与 Android 端 UI 对齐**。

## 结论速览（2026-12-28 实测）

**全量功能与布局可跑通；新版已切换至仓库根目录全站，旧版完整保留在 `legacy/`。**

- 已按 Android 端 `ui/` 布局重写全部 **15 个路由**：`practice`、`mode`、`quiz`、`result`、`review`、`knowledge`、`knowledgeRun`、`terms`、`termRun`、`search`、`settings`、`licenses`、`agreement`、`feedback`、`bankUpdate`，加上首次启动的两步引导页、右侧抽屉、题目面板 Sheet、重命名/确认/导入对话框与 Toast。
- 业务逻辑与数据契约沿用网页版：`localStorage['junli_web_v1']`、`formatVersion=1` 备份互通、hash 路由、四种练习模式、考试 100 题 / 30 分钟、错题本、自动翻页、存档卡片可配字段、覆盖/融合导入导出、FormSubmit 反馈与题库更新。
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

# 3. 本地预览（不可 file:// 打开）
python -m http.server 8766 --directory app/build/dist/wasmJs/productionExecutable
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
- **全站文案对齐旧版**：菜单项、页面标题（刷题/速记/名词/设置/题库更新/反馈/开源软件许可/用户协议/搜索）、按钮（新练习/新考试/新速记/新名词/查看题目与答案/再来一次/返回存档/已记住/显示解释/下一个/返回列表/添加附件/发送…）、空态、结果页评语与统计行、交卷确认、导入说明、引导页与协议正文均按 `legacy/app.js` 对齐；`MochiTextField` 不再传 `maxLength`（其内置字数条在旧版不存在），搜索 / 反馈 / 题库更新的字数提示改为旧版样式的单独一行，仅在旧版有的位置显示。
- **语言标签兜底**：少数浏览器 / WebView 的 `navigator.languages` 可能含非法标签（如 `zh;q=0.9`），Compose 用 `new Intl.Locale(tag)` 解析会抛 `RangeError` 白屏；`index.html` 在启动前过滤非法标签并兜底 `zh-CN`。
- **复查修正（对照旧版逐项核对）**：
  - 无效/已删除存档路由：`quiz`/`result`/`review`/`knowledgeRun`/`termRun` 缺失存档时按旧版跳回上级或主页面，不再白屏；已完成的刷题存档在 `quiz` 路由自动跳结果页，过期考试自动交卷。
  - 题目回顾进入时定位到作答页最后停留的题号（`save.index`），与旧版一致。
  - 知识点「跳过」在无下一条时不再把 `currentId` 置空导致误判「全部记住了」。
  - 搜索页每次进入重置分类为「全部」；名词解释退出再进入会重新收起解释。
  - 题库更新页每次进入清空上次附件；附件按旧版规则去重、超额提示「最多添加 5 个附件」，提交时按当前列表上传（移除的附件不会再被带上），仅在有附件时提交「附件数量」。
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

## 与生产版的关系

- 题库 JSON 与备份格式（`formatVersion=1`）继续复用根目录 `data/` 与 `localStorage['junli_web_v1']`。
- 生产版旧文件已移至 `legacy/`，根目录由新版接管。
