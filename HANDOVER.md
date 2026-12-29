# 军理刷题 · 网页版应用交接文档

> **2026-12-28 架构变更**：仓库根目录已切换为 Kotlin/Wasm + Compose Multiplatform + Mochi Compose 新版；本文描述的纯静态旧版源码现完整保留在 `legacy/`（入口、目录、缓存版本等按 `legacy/` 下实际文件为准）。新版结构、构建流程与交互见 [`experimental/mochi-wasm/README.md`](./experimental/mochi-wasm/README.md)。
>
> 交接日期：2026-12-28  
> 当前网页版版本：`1.21`（旧版见 `legacy/js/core.js` 的 `APP_VERSION`，新版见 `experimental/mochi-wasm/app/.../Models.kt` 的 `APP_VERSION`）  
> 在线地址：<https://surinchi.github.io/junli-quiz/>  
> 源码仓库：<https://github.com/SurinChi/junli-quiz>（分支 `main`，GitHub Pages 从仓库根目录直接发布）  
> 交接时功能代码提交：`48ae9b2`（文档更新可能在其后单独提交）

## 1. 项目定位

`web/` 是《军理刷题》的**普通 Web / PWA 版本**，不是 Android 的 WebView 壳，也不是 Mochi Compose 的 Kotlin/Wasm 版。

- 纯静态：HTML + CSS + 原生 ES Module JavaScript。
- 无构建步骤、无 npm 依赖、无后端服务。
- 直接托管在 GitHub Pages 的项目站点路径 `https://surinchi.github.io/junli-quiz/`。
- 学习数据只保存在当前浏览器的 `localStorage`；跨设备/跨端通过「设置 → 数据迁移」导出/导入单个 JSON 备份。
- 题库、知识点、名词数据从 Android 版 `app/src/main/assets/` 复制而来。

## 2. 仓库与发布位置

| 位置 | 用途 | 远端 |
| --- | --- | --- |
| 项目根目录 `app/` 等 | Android 工程（Kotlin + Jetpack Compose） | 根目录当前没有 git 仓库 |
| `web/` | 网页版全部源码，独立 git 仓库 | `https://github.com/SurinChi/junli-quiz.git`，分支 `main` |
| `publish/` | Android 发布仓库，只放 README 和 APK | `https://gitee.com/surinchi/junli-quiz-releases.git` |

网页版发布不需要构建：修改 `web/` 后提交并 push `main`，GitHub Pages 会自动重新发布。`.nojekyll` 用于关闭 Jekyll 处理。

> 网页版本与 Android 版本独立迭代。交接时 Android 是 `1.20`（versionCode 21），网页版是 `1.19`。网页版没有检查/下载更新功能，`APP_VERSION` 只用于反馈元数据等展示，不控制发布或兼容性。

## 3. 目录结构

```text
web/
├── index.html               # 页面壳：挂载点、manifest、图标、入口脚本
├── app.js                  # 页面渲染、路由、答题/存档/搜索/导入导出/表单等全部业务
├── js/
│   └── core.js             # 常量、SVG 图标、工具函数、localStorage 状态、对话框
├── styles.css              # 全部样式（iOS 风格、暗色模式、≥700px 宽屏）
├── sw.js                   # Service Worker（离线缓存，网络优先）
├── manifest.webmanifest    # PWA 配置
├── data/
│   ├── questions.json      # 1085 道单选题
│   ├── knowledge.json      # 416 条知识点
│   └── terms.json          # 15 个名词解释
├── assets/
│   ├── avatar.png          # 作者头像（SurinChi 抽屉行）
│   ├── chunli.jpg          # 致谢头像“春离安然～”
│   ├── icon-192.png / icon-512.png / apple-touch-icon.png / favicon.png
│   │     # 1.22 起由 Android 新 app icon（书本、金星与红花）生成，旧版 legacy/assets/ 同步
├── README.md               # 维护者速览
├── HANDOVER.md             # 本交接文档
├── LICENSE
└── .nojekyll
```

没有 `package.json`、没有测试目录、没有 CI workflow。验证靠本地静态服务器 + 浏览器手动/自动化检查。

## 4. 数据文件格式

三份 JSON 与 Android 共用；网页启动时 `fetch('./data/...')` 一次加载到内存，并建立 `qById` / `kById` / `tById` 三个 `Map`。

### questions.json（数组，1085 项）

```json
{
  "id": 97,
  "chapter": "中国国防",
  "type": "single",
  "stem": "题干……",
  "options": ["A 内容", "B 内容", "C 内容", "D 内容"],
  "answers": [0]
}
```

- `answers` 是选项下标集合（0-based）；当前题库只有单选，但保存/比较逻辑按集合处理。
- 题目 `id` 是历史答题记录和存档按 ID 引用的主键，**不要随意改已有题目 ID**。

### knowledge.json（数组，416 项）

```json
{ "id": 1, "chapter": "中国国防", "index": 1, "content": "知识点正文……" }
```

- `index` 是该章节内的序号（展示用）。

### terms.json（数组，15 项）

```json
{ "id": 1, "term": "名词", "definition": "解释正文……" }
```

> 网页版没有 Android 启动时的全量存档清洗逻辑。替换题库时尽量保持 ID 稳定；如果删除了题目/知识点/名词，老存档可能缺题或进度对不上，需要同步做数据迁移或让用户用备份重建。导入备份时会清洗无效 ID。

## 5. 运行与调试

在仓库根目录启动静态服务器：

```powershell
python -m http.server 8765 --directory web
```

打开：

```text
http://127.0.0.1:8765/?nosw#/practice
```

- `?nosw` 只用于调试：`init()` 检测到查询串里有 `nosw` 时不注册 Service Worker，避免旧缓存干扰。正式访问 `/junli-quiz/` 不带 `nosw`。
- 必须通过 HTTP/HTTPS 打开；直接双击 `index.html`（`file://`）时 `fetch` 题库会失败。
- 页面使用 ES Module；应用状态和主要逻辑都在 `app.js`/`js/core.js`，浏览器 DevTools 里可以查看 `localStorage['junli_web_v1']`。
- 换行/编码统一用 UTF-8（LF 或 CRLF 在 git 下会提示转换警告，不影响运行）。

## 6. 架构与关键机制

### 6.1 单页 + hash 路由

`app.js` 不使用框架和虚拟 DOM：每个页面是一个返回 HTML 字符串的 `renderXxxScreen()`，再由对应 `bindXxx()` 绑定事件；`renderApp(keepTimers)` 负责整页替换。

- 路由在 `location.hash`，所以 GitHub Pages 不需要 404 回退页。
- 主流程：`init()` 加载题库 → 绑定 `hashchange` → `renderApp(false)` → 按路由调用 `bindForRoute()`。
- 页面内操作（选项、翻题、搜索筛选等）需要保留答题计时器/自动下一题时调用 `renderApp(true)`：不清定时器、保留原 `.screen` 的滚动位置。
- 真正切换路由时 `hashchange` → `renderApp(false)` → `cleanupScreen()` 清理当前页面定时器，`closeDrawer()` / `closeSheet()`。
- `parseRoute()` 无法识别的路由退回到 `#/practice`；没有 hash 时 `history.replaceState` 设为 `#/practice`。
- 非首页的返回目标由 `parentHashFor(route)` 计算；从一级页进入二级页时 `returnHash` 记住来源，返回/右滑回 `returnHash`。

路由表：

| Hash | 页面 |
| --- | --- |
| `#/practice` | 刷题（一级页，底部三标签：刷题/速记/名词） |
| `#/knowledge` / `#/terms` | 速记列表 / 名词列表 |
| `#/mode/<sequential\|random\|wrong\|exam>` | 某模式存档列表 |
| `#/quiz/<saveId>` | 答题/考试进行页 |
| `#/result/<saveId>` | 练习完成/考试分析页 |
| `#/review/<saveId>` | 只读题目与答案回顾 |
| `#/knowledge/run/<saveId>` / `#/terms/run/<saveId>` | 速记/名词进行页 |
| `#/search` | 搜索（带分类 chips） |
| `#/settings` | 设置（答题设置、存档卡片、答题记录、存档、数据迁移、题库） |
| `#/licenses` / `#/agreement` | 开源许可 / 用户协议 |
| `#/feedback` / `#/bankUpdate` | 反馈 / 题库勘误/新增（FormSubmit） |

### 6.2 核心状态（localStorage）

`core.js`：

- `STORAGE_KEY = 'junli_web_v1'`；`state = loadState()`，`saveState()` / `saveStateSoon()`。
- 所有写入都是整个对象 `localStorage.setItem(STORAGE_KEY, JSON.stringify(state))`；`saveStateSoon()` 有 300ms 防抖（用于滑杆拖动）。
- `saveState()` 捕获异常后静默忽略（配额满或隐私模式会丢失持久化），排查用户“设置没保存”时先检查这里和站点存储。
- 其它独立 localStorage 键：`junli_default_version`（`"legacy"` / `"new"`，根地址默认进入哪一版，两版设置页均可切换）、`junli_announcement_seen`（已看过的 `APP_VERSION`，用于重要更新公告）、`junli_web_dock_panel`（新版宽屏题目面板停靠偏好）。这些键不进备份。

`state` 结构：

```jsonc
{
  "onboarded": true,
  "settings": {
    "autoAdvanceEnabled": true,
    "autoAdvanceSeconds": 0.7,          // 新用户默认；范围 0–10，最多一位小数
    "saveCardShowAccuracy": true,
    "saveCardShowTime": false,
    "saveCardShowStatus": false,
    "saveCardShowProgress": true,
    "autoAdvanceDefaultMigrated": true,  // loadState 内部标记；旧默认 3.0 会一次性迁移到 0.7
    "instantSubmit": false              // 取消二次确认：开启后选中答案即提交（非考试模式）
  },
  "questionRecords": {
    "97": { "attempts": 1, "wrongs": 1, "lastCorrect": false }
  },
  "quizSaves": [
    {
      "id": "q...", "mode": "sequential", // sequential | random | wrong | exam（内部小写）
      "createdAt": 0, "updatedAt": 0, "pinned": false, "name": "",
      "timeSpentMs": 0,                   // 内部字段名，备份时转 timeSpentMillis
      "questionIds": [97, 98],
      "answers": { "97": [1] },           // qid -> 选中的选项下标数组
      "submittedIds": [97],               // 非考试模式下已提交的题
      "index": 0,
      "deadlineEpochMs": null,            // 仅考试有
      "completed": false, "autoSubmitted": false
    }
  ],
  "knowledgeSaves": [
    { "id": "k...", "createdAt": 0, "updatedAt": 0, "pinned": false, "name": "",
      "timeSpentMs": 0, "masteredIds": [1], "currentId": 2 }
  ],
  "termSaves": [
    { "id": "t...", "createdAt": 0, "updatedAt": 0, "pinned": false, "name": "",
      "timeSpentMs": 0, "seenIds": [1], "currentId": 1, "rounds": 0 }
  ]
}
```

- 旧版本可能还残留 `updateCheckMode`（更新功能已删除）；网页版不读取它，导入覆盖时会被忽略。
- `loadState()` 用默认值合并旧对象，所以新增 `settings` 字段有默认值；数组字段缺失会回退 `[]`。修改结构时必须保留迁移逻辑或更换 `STORAGE_KEY`。

### 6.3 刷题逻辑

常量在 `core.js`：`RANDOM_COUNT = 20`、`EXAM_COUNT = 100`、`EXAM_DURATION_MS = 30min`。

- `startNewQuizSave(mode)`：
  - `sequential`：全部 1085 题，按题库顺序；
  - `random`：打乱后取 20；
  - `wrong`：`questionRecords[id].wrongs > 0` 的题打乱后全部（没有错题时只 toast 不创建）；
  - `exam`：打乱后取 100，设置 `deadlineEpochMs = now + 30min`。
- 考试由 `ensureQuizRuntime(save)` 启动 200ms tick：`quizTick()` 更新 `#exam-timer`，到点 `submitExamSave(save, true)` 自动交卷；交卷前不显示对错。
- 非考试：选选项只写入 `answers` 并即时保存；点「提交」才写 `submittedIds` 和全局 `questionRecords`。答对且开启自动下一题时进入倒计时，到期 `advanceAfterAuto()`；可在题目面板/返回/切题时取消。
- 交卷/练习完成：
  - 非考试完成时只统计已提交且与 `q.answers` 集合相等的题；未提交的题不计入正确，但 `resultTotal = questionIds.length`。
  - 考试交卷时会把**已作答**的题记录到全局 `questionRecords`，`completed=true`，`autoSubmitted` 标记是否超时自动交卷。
- `recordAttempt(id, correct)`：`attempts+1`、答错 `wrongs+1`、更新 `lastCorrect`。
- 存档卡片：`saveMeta()` 根据设置显示正确率/用时/状态；正确率按“已作答的题”为分母（避免 1085 题存档只答 1 题显示 0%）；`saveProgress` 用已作答比例。排序用 `sortSaves()`：置顶优先，其次 `updatedAt` 降序。
- 姓名：`displayName(save)` = 自定义 `name`，空则 `formatTime(createdAt)`；重命名最多 24 字。
- 行内「更多」菜单提供置顶/取消置顶、重命名、删除。

### 6.4 结果页与只读回顾

- 结果页 `renderResultScreen(id)` 读 `quizSaves` 中已完成存档，计算正确/答错/未答；显示「查看题目与答案」（`#review-btn`）→ `#/review/<saveId>`；练习结果显示同样按钮（不仅限考试）。
- `renderReviewScreen(id)`：
  - 模块变量 `reviewSaveId`/`reviewIndex` 记录当前回顾状态；从结果页进入会按 `save.index` 定位初始题。
  - 选项用只读 `<div class="option readonly">`，CSS `pointer-events:none`，没有绑定选择事件；不存在修改答案入口。
  - 正确选项绿色，已选错误红色，其它按是否已作答变淡；显示“回答正确/错误/未作答”、正确答案、你的答案。
  - 底部上一题/下一题；顶部「题目」按钮打开只读 `openReviewPanel()`（复用 `.sheet` 样式，5 列网格，绿对/红错/灰未答/金圈当前）。
  - 返回按钮 / 右滑回 `#/result/<saveId>`；`renderResultScreen` 会把 `reviewSaveId` 置空，保证下次进入重新按存档 index 定位。
- 只读判断：`counted = selected.length > 0 && (mode === 'exam' || submittedIds.includes(q.id))`；考试已选即算作答，非考试只看已提交集合。

### 6.5 速记与名词

- 速记：`startNewKnowledgeSave()` 从 `knowledge[0]` 开始；`已记住` 把当前 id 加入 `masteredIds` 并找下一条未掌握；`跳过` 不动掌握集合，只找下一条；全部掌握后 `currentId=null`，页面显示「全部记住了」。
- 名词：`startNewTermSave()` 随机选一条作为 `seenIds=[picked]`；`显示解释` 由模块变量 `revealedTermId` 控制（同一轮切换题会重置）；`下一个` 从未见集合随机取；全部看完后显示「开始新一轮」，`rounds+1`、重置 `seenIds` 为新的随机一条。
- 两个页面都通过 `startTiming(kind, save)` 每秒累计 `timeSpentMs`（与刷题共用计时器）。

### 6.6 搜索（v1.21 分类 chips）

- 入口：一级页顶栏左上 `[data-open="search"]` → `#/search`。
- `renderSearchScreen()` 只搭建输入框和 `#search-results` 容器；`bindSearch()` 重置 `searchFilter='all'`、监听 input、调用 `updateSearchResults()`。
- 匹配：
  - 题目：`stem`、任一 `options` 或 `answers` 对应选项文本包含关键词（忽略大小写；旧版 `take` 前 40 条，最多显示 40）；
  - 知识点：`knowledge` 条目的 `content` 或 `chapter` 包含关键词，列出匹配条目（旧版前 40 条），点击弹窗显示「章节 · 第 N 条」与完整内容；
  - 名词解释：`terms` 条目的 `term` 或 `definition` 包含关键词，列出匹配条目（旧版前 40 条），点击弹窗显示术语与完整释义；
  - 刷题存档：自定义名称或模式标题；
  - 知识点/名词存档：名称，或固定词“知识点速记/速记”“名词解释/名词”。
- 分类：`all`（全部）、`questions`（题目）、`quiz`（刷题）、`knowledge`（知识点，含知识点条目 + 存档）、`terms`（名词，含名词解释条目 + 存档）。`counts` 始终按完整结果集计算；`.chip-row` 横向滚动；选中样式 `.chip.active`。
- 单分类无结果时仍保留 chips，并显示「这个分类下没有结果」；全量无结果显示「没有找到相关内容」。
- 点击题目行弹 `showDialog` 显示题干、选项、正确答案；点击知识点/名词条目弹窗显示完整内容；点击存档行调用 `openSave(kind, id)`。
- 重要更新公告（v1.21）：`APP_VERSION` 与 `localStorage['junli_announcement_seen']` 不同时弹窗，含 4 项：取消二次确认（内联开关）、优化加载策略、支持切换版本网站、优化查找策略。

### 6.7 设置

`renderSettingsScreen()` / `bindSettings()`：

- 答题设置：`set-auto-enabled`；滑杆 `#seconds-slider`（0–10 步长 0.1）与精确输入对话框（0–10、最多 1 位小数）；滑杆输入用 `saveStateSoon()`，change 持久化。`.slider-row.no-swipe` 是右滑返回的排除区域。
- 存档卡片四个开关：`saveCardShowAccuracy/Time/Status/Progress`，实时影响列表显示。
- 答题记录：`清除答题记录` 清空 `questionRecords`（不影响存档）。
- 存档：删除全部刷题/知识点/名词存档，需确认。
- 数据迁移：见第 8 节。
- 题库：显示题库版本 `1.6`、题目数量。
- **没有更新区域**，不会访问 Gitee 发行版 API。`APP_VERSION` 不再是更新检查版本号。

### 6.8 抽屉 / 弹窗 / 底部面板

- 抽屉 `openDrawer()`：追加 `#drawer-layer`，上半为可滚动菜单 `.drawer-body`，行顺序固定为：
  1. 设置、题库勘误/新增、反馈、开源软件许可、用户协议、切换新版（`data-drawer="new"`，跳 `../?force=new` + 当前 hash）
  2. 底部作者/贡献者展示框 `.authors-box`（固定在抽屉底部，不随菜单滚动）：左「作者 SurinChi」头像 `assets/avatar.png`，点击新标签打开 `https://surinchi.github.io`；右「贡献者 春离安然～」头像 `assets/chunli.jpg`，`data-drawer="ack"`，点击处理器直接 `return`（只有按压态，不跳转、不关闭抽屉）
- 行图标用 `ic()`（`core.js` 中内联 SVG path，不依赖图标字体）。
- `showDialog()`：基于 Promise 的确认/消息框；`actions.length > 2` 时纵向排列；按钮 `onClick` 返回 `false` 可阻止关闭。
- `inputDialog()`：重命名（最多 24 字）、精确停留时间校验。
- 底部面板：`openSheet(html, after)` 追加 `#sheet-layer`，`closeSheet()` 关闭；目前用于答题面板、只读回顾面板。

### 6.9 右滑返回

全局 `pointerdown/move/up` 监听 `#app`：

- 只对存在父路由的页面生效；横向右滑位移超过 `min(80, window.innerWidth*0.18)` 且横向大于纵向 1.2 倍时 `navigate(parentHashFor(currentRoute))`。
- 目标处于 `textarea, select, input:not([type=checkbox]):not([type=radio]), .no-swipe` 时不启动；设置页滑杆行 `.no-swipe` 生效。
- 触发后 `suppressClickUntil` 抑制随后 350ms 的 click，防止误开行/误选选项。

## 7. 界面、宽屏与 PWA

### 7.1 视觉

- 普通 Web CSS 模仿 Mochi/iOS 风格，不引入 Mochi Compose 或其他 UI 库。
- `:root` 定义颜色/圆角/阴影变量；`@media (prefers-color-scheme: dark)` 是暗色主题（背景不是纯黑，`#131316`）。
- 字体使用系统字体栈（`-apple-system`, `PingFang SC`, `Microsoft YaHei` 等）。
- 玻璃效果依赖 `backdrop-filter`，现代浏览器支持；低端设备/不支持时会自动退化为半透明背景（不影响功能）。

### 7.2 响应式断点

- `< 700px`：手机全屏单列（最大 `480px` 宽居中）。
- `>= 700px`（`styles.css` 末尾 `@media (min-width: 700px)`）：
  - `#app` 是圆角居中应用窗口：`width: min(calc(100vw - 40px), 1120px)`、`height: calc(100dvh - 40px)`；
  - `.content` 最大 900px 居中，带 `.content.narrow` 的页面（设置、搜索、表单、协议、结果/回顾）最大 720px；
  - 练习模式 `.mode-card` 两列卡片；底部标签栏保持居中悬浮；
  - 题目面板 `.question-grid` 8 列；底部 `.sheet` 最宽 860px；
  - `drawer` 变成带外边距的圆角浮层；`.next-fab`（OOBE）用 `right: calc(50vw - min(50vw - 20px, 560px) + 44px)` 跟随应用边缘；
  - 暗色宽屏背景使用 `@media (min-width: 700px) and (prefers-color-scheme: dark)`。
- 修改宽屏布局时同时检查手机（约 390–430px）、平板（约 744–820px）、桌面（≥ 1264px）。上次实测 1264×805、752×1061、约 500px 窄屏。

### 7.3 PWA / Service Worker

- `manifest.webmanifest`：`display: standalone`、`orientation: portrait`、`start_url/scope: "./"`；1.22 起图标由 Android 新 app icon 生成，`background_color` / `theme_color` 为 `#1D2A15`；新旧版加载画面也显示 `assets/icon-192.png`。
- `sw.js`：
  - `CACHE` 当前为 `junli-web-v9`（旧版 `legacy/sw.js`；新版根 `sw.js` 的缓存名由 `deploy.mjs` 按预缓存内容与 SW 模板哈希生成，当前为 `junli-wasm-75429427e3`）；
  - install 阶段用 `fetch(url, { cache: 'no-store' })` 预缓存 `ASSETS` 并 `skipWaiting()`；
  - activate 阶段删除其它 cache 版本并 `clients.claim()`；
  - fetch 只拦截同源 GET：先 `fetch(request, { cache: 'no-store' })`，成功则复制进 cache，失败才 `cache.match(request)`；导航请求兜底 `index.html`；跨域（如 FormSubmit）不拦截；
  - `?nosw` 时不注册 SW。
- **更新发布注意**：任何 `legacy/` 静态资源修改后，建议把 `CACHE` 递增（如 `v9` → `v10`）再 push。SW 已是网络优先且绕过 HTTP cache，正常在线一两次刷新即可看到新版；递增 cache 名能确保切换时清掉旧缓存并重新预缓存全部 `ASSETS`。
- **新增资源要加入 `ASSETS`**（如新头像、图片、字体）；否则首次离线前不会预缓存，但联网后运行时会被缓存。新资源路径/文件名保持不变，否则旧缓存兜底会 404。
- 首次访问后离线刷新可用（已实测旧版 v4 机制与当前同类逻辑）；首次打开仍需联网下载约几 MB（题库 JSON + 脚本/样式/头像）。手机浏览器是否允许安装 PWA 取决于浏览器。

### 7.4 题库云拉取更新（1.22 起，新旧版共用）

- 远端 `gitee.com/surinchi/junli-quiz-data` 的 `main` 分支；因 raw 返回 451 且无 CORS，统一走 Gitee OpenAPI `contents?ref=main` 读取 base64 并 UTF-8 解码。
- 旧版实现在 `legacy/js/bank.js`，新版在 `experimental/mochi-wasm/.../BankUpdater.kt`；两版共用 `localStorage` 键 `junli_bank_active_v1` / `junli_bank_staged_v1` / `junli_bank_notice_v1` / `junli_bank_check_at_v1`，与 `junli_web_v1` 存档隔离。
- 启动先提升 staged 为 active，再加载题库（优先 active，否则静态 `data/*.json`）；后台静默检查并下载到 staged，下次打开生效并弹「题库已更新」公告；校验远端必须保留当前全部题目/知识点/名词 ID。设置页有「题库静默更新」开关；匿名 Gitee API 有 WAF 限流，自动检查带 30 分钟冷却。

## 8. 数据导出 / 导入（与 Android 互通）

### 8.1 文件与界面

- 导出：设置 → 数据迁移 → 导出数据；`exportBackupFile()` 生成并下载 `junli-quiz-backup-YYYYMMDD-HHmmss.json`。
- **格式不是 ZIP**，就是一个 UTF-8 JSON 文件。
- 导入：设置 → 数据迁移 → 导入数据 → 选择 `.json`（`input#import-file`，accept `.json,application/json,text/plain`）。
- 流程：读文件（>5MB 拒绝）→ `JSON.parse` → `normalizeBackupObject(raw)` 校验 → `showDialog` 显示备份题数/存档数以及两种方式说明，按钮「取消 / 覆盖导入 / 融合导入」（3 个按钮时 `showDialog` 自动纵向）→ `applyBackupImport(parsed, mode)` → `renderApp(true)` 刷新设置页 → 结果弹窗。
- 校验失败或读取失败给「导入失败」弹窗，不会改动现有数据（校验/清洗全部在内存完成）。

### 8.2 JSON 格式（canonical：以 Android 原生字段名为准）

```jsonc
{
  "app": "junli-quiz",
  "formatVersion": 1,
  "exportedAt": 1798350000000,
  "source": "web",                    // web 或 android（仅信息）
  "data": {
    "settings": {
      "autoAdvanceEnabled": true,
      "autoAdvanceSeconds": 0.7,
      "saveCardShowAccuracy": true,
      "saveCardShowTime": false,
      "saveCardShowStatus": false,
      "saveCardShowProgress": true
      // Android 导出还可能有 updateCheckMode: "STARTUP" | "NEVER"；Web 导入忽略
    },
    "questionRecords": {
      "97": { "attempts": 3, "wrongs": 1, "lastCorrect": true }
    },
    "quizSaves": [
      {
        "id": "androidtest1", "mode": "RANDOM",   // 大写：SEQUENTIAL/RANDOM/WRONG/EXAM
        "createdAt": 0, "updatedAt": 0, "pinned": false, "name": "",
        "timeSpentMillis": 123456,                  // 注意不是 Web 内部的 timeSpentMs
        "questionIds": [98, 99, 100],
        "answers": { "98": [3] },
        "submittedIds": [98],
        "index": 1,
        "deadlineEpochMs": 0,                       // 仅考试存在时必须有
        "completed": false, "autoSubmitted": false
      }
    ],
    "knowledgeSaves": [
      { "id": "k1", "createdAt": 0, "updatedAt": 0, "pinned": false, "name": "",
        "timeSpentMillis": 0, "masteredIds": [1, 2], "currentId": 3 }
    ],
    "termSaves": [
      { "id": "t1", "createdAt": 0, "updatedAt": 0, "pinned": false, "name": "",
        "timeSpentMillis": 0, "seenIds": [1, 2], "currentId": 2, "rounds": 1 }
    ]
  }
}
```

关键字段说明：

- `formatVersion` 目前只接受 `1`；`app` 必须严格为 `junli-quiz`。
- Web 内部小写 `mode`、`timeSpentMs` 在 `makeBackupObject()` 转成大写 `mode`、`timeSpentMillis`；导入 `normalizeBackupObject()` 再转回内部小写和 `timeSpentMs`。
- `currentId` 为空/无掌握时为 null 或字段省略；Android/Web 都兼容。Web 导入后会重新定位当前条（见清洗逻辑）。
- 数字时间戳是毫秒（13 位）；`createdAt`/`updatedAt` 必须为正数；`timeSpentMillis` 非负。
- Android 导出的 `autoAdvanceSeconds` 是 Float，JSON 里可能长这样：`8.399999618530273`；Web 导入用 `round1(clamp(...))` 归一到 `8.4`。导出 Web 的是已四舍五入的一位小数。
- 网页导入会过滤掉题库中不存在的题目 ID；`formatVersion` 大于 1 也会拒绝。

### 8.3 覆盖 / 融合语义（两端必须保持一致）

- **覆盖**（`overwrite`）：
  - 用备份 `data` 替换本机 `settings`（Web 缺失字段用 `defaultState().settings` 补）、`questionRecords`、`quizSaves`、`knowledgeSaves`、`termSaves`；设置里的旧额外字段（如 `updateCheckMode`）在 Web 被丢弃，同时保留 `onboarded=true` 和迁移标记。
  - Android 覆盖：`settings` 存在则更新 autoAdvance 开关/秒数、更新提醒模式（若备份有 `updateCheckMode`）、存档卡片四项开关；并写入各自 SharedPreferences。
- **融合**（`merge`）：
  - 保持本机设置不变（不使用备份 settings）。
  - `questionRecords`：每道题 `attempts = 本机 + 备份`、`wrongs = 本机 + 备份`；`lastCorrect`：比较合并前 `attempts`，较大的一方胜出；相等时取备份值（若备份缺失则保留本机）。
  - 三类 `saves`：按 `id` 取并集；同 ID 保留 `updatedAt` 较大的一份（相等保留本机）。不是字段级 union；同一 ID 在两端分头继续的存档会丢掉较旧那份的变更。
  - 网络导入后都会过滤无效题 ID、重算刷题存档 index、清洗知识点当前条目、丢弃没有有效题的空存档、名称 normalize 到 24 字。
- 导入成功后两端都提示成功并在 Android 清空旧的 `SessionStore` 活跃会话（避免旧会话回放覆盖导入结果）；Web 只存 localStorage。

### 8.4 Android 侧对应实现

- 编解码/校验/合并：`app/src/main/java/com/dsh/junli/data/JunliBackup.kt`（`JunliBackupCodec`、`BackupSettings`、`JunliBackupData`、`BackupImportMode`、`BackupImportResult`、`BackupFormatException`）。
- VM：`QuizViewModel.buildBackupJson()` / `importBackupJson(json, mode)`，并在 `cleanImported*` 中清洗。
- 入口：`ui/screens/SettingsScreen.kt` 的「数据迁移」；导出用 `ActivityResultContracts.CreateDocument("application/json")`，导入用 `OpenDocument()`；选择文件解析成功后**弹窗**显示备份概要并提供「覆盖导入 / 融合导入 / 取消」。这是 Android 1.20 的交互。
- 文件选择器能读 `.json` 文本即可；Android 不需要存储权限（SAF）。

## 9. 反馈 / 题库勘误/新增（FormSubmit）

- 端点：`FORM_ENDPOINT = https://formsubmit.co/ajax/fefd9a52529fdb8abd5a26d33ed06ed4`（`web/js/core.js`）。它是 FormSubmit 的随机别名，不包含明文邮箱；**不要换回明文邮箱**。
- 页面：`renderFeedbackScreen()`（单 textarea 反馈内容 + 可选联系方式）；`renderBankUpdateScreen()`（更新说明 + 可选联系方式 + 附件最多 5 个/合计 ≤10MB，客户端选文件时检查）。
- 提交：`submitFormData(fields, files)` 用 `fetch` + `FormData` POST；字段包括 `_subject`、`_template=table`、`_captcha=false`、`_url`（当前页面 URL，不含 hash）、类型、应用版本 `APP_VERSION`、题库版本 `BANK_VERSION`、题目数量、`navigator.userAgent`、提交时间、用户内容；联系方式非空追加「联系方式」，像邮箱时追加 `_replyto`；附件字段名为 `attachment`（多个同名）。
- 浏览器会自动发送当前站点 Origin/Referer，这是合法的；**不要尝试从浏览器伪造** `feedback.surinchi.github.io` / `tiku.surinchi.github.io`（这两个虚构域名仅 Android 原生客户端使用，网页版已弃用）。
- 结果解析：`success === "true"` → 成功弹窗；否则若 message 含 `activat`/`激活` → 提示首次激活；否则错误弹窗。FormSubmit 首次使用需作者邮箱点激活链接；别名/邮箱关系由 FormSubmit 账号维护。
- 风险：第三方免费服务、无 SLA、可能存在反垃圾限流或条款变化；附件总上限 10MB（官方文档口径）。不要把反馈通道当关键数据备份或高并发接口。

## 10. 安全与隐私注意

- 所有动态拼接进 `innerHTML` 的用户/备份内容都应经过 `esc()`（`core.js` 已有转义）；新增渲染函数不要直接插用户输入。
- `normalizeBackupObject()` 是导入不可信文件的唯一边界：校验 `app`、`formatVersion`、字段类型与数值范围；仍建议限制备份文件 ≤5MB（已做）。Android 侧另有自己的 `JunliBackupCodec.decode` 校验，不能只依赖一端。
- 没有账号、token、cookie；没有后端。远端请求只有 FormSubmit（用户输入并点击发送时）和静态资源加载（GitHub Pages、`data/`、`assets/`）。
- 站点没有配置 CSP；若之后要加严格 CSP，注意 `style="..."` 内联样式（当前模板大量使用）、`onclick="location.reload()"`（题库加载失败页）以及 `backdrop-filter` 等。
- `LICENSE_ENTRIES`（许可页）里放的是开源组件/数据来源说明；新增三方依赖时同步更新该列表与 `web/README.md`。

## 11. 常见修改指引

### 修改题目/知识点/名词

1. 在 `data/*.json` 替换或追加；尽量保留已有 ID。
2. 若必须增删已有 ID，需要评估老存档引用，必要时写 `loadState()` 迁移或提供新备份。
3. 同步 Android 的 `app/src/main/assets`（如需要）。网页与 Android 备份互通依赖同一套 ID 和 `formatVersion=1`。

### 修改设置/默认停留时间

- 默认值在 `core.js` 的 `defaultState()`；Web 已有旧默认 3.0 → 0.7 的 `autoAdvanceDefaultMigrated` 一次性迁移。若再次更改默认值，不要破坏已有用户自定义值，可用新的迁移标记。
- 添加开关：`defaultState().settings`、`renderSettingsScreen()`、`bindSettings()`、需要的话 `makeBackupObject()`/`normalizeBackupObject()` 以及 Android `BackupSettings` 同步。
- 导出/导入格式变更必须升级 `formatVersion` 并保留旧版本 decode 分支。

### 添加题目/存档字段

- Web 内部存档结构、`makeBackupObject()`、`normalizeBackupObject()`、`cleanImported*()` 以及 Android `SaveModels.kt`/`SaveStore.kt`/`JunliBackup.kt` 都要同步；否则一键互导会丢字段/校验失败。
- 修改 `STORAGE_KEY` 会丢老用户数据，优先做兼容迁移。

### 新增页面

1. `parseRoute()` 添加 hash。
2. `parentHashFor()` 设置返回/右滑父页面。
3. 写 `renderXxxScreen()` + `bindXxx()`；`renderApp()` switch 和 `bindForRoute()` switch 都加分支。
4. 新增 CSS 类；检查窄屏/宽屏；新资源加入 `sw.js` 的 `ASSETS`。
5. 若页面从一级页进入，先用 `returnHash = currentHash()`（可参照 `bindRootShell()`/`openDrawer()`）。

### 新增或修改 `sw.js`

- 递增 `CACHE` 版本，避免旧缓存。
- 不要在缓存里存非 GET 或跨域响应（当前 handler 仅同源 GET）。
- 改完本地用 `?nosw` 调试功能，再用不带 `nosw` 的正式地址（或 Chrome DevTools Application → Service Workers）验证离线/更新。

## 12. 发布与回滚

### 发布网页版

```powershell
cd D:\Surin\Code\Android\JunliQuiz\web
git status
# 如改了静态资源，先把 sw.js 的 CACHE 从 junli-web-v6 递增
git add -A
git commit -m "..."
git push origin main
```

- 推完等 GitHub Pages 构建（通常几十秒到几分钟）；检查 `https://surinchi.github.io/junli-quiz/` 返回 200，并验证 `sw.js` 已指向新 `CACHE`、`app.js` 已包含改动。
- 无需手动构建、无需上传产物；GitHub Pages 项目页 Base 路径由相对路径 `./` 自动适配 `/junli-quiz/`。
- 不要修改 `SurinChi.github.io` 个人主页仓库；本项目网页版是独立仓库 `SurinChi/junli-quiz`。
- 本地静态服务器的 `?nosw` 只是调试开关，不要把带 `nosw` 的地址当正式分享地址。

### 回滚

- 最简单：`git revert <坏的 commit>` 后 push；或检出上一个提交重新发布。
- 回滚后务必把 `sw.js` 的 `CACHE` 改为新的唯一名字（不要仅回退到旧 cache 名），让已安装旧 SW 的客户端重新安装并清理缓存。
- GitHub Pages 自身的 HTTP 缓存可能让首次刷新较慢；SW 已使用 `cache: 'no-store'` 绕过旧 HTTP 缓存，必要时告知用户刷新一两次或清站点 SW。

### Android 发布（相关但独立）

- Android 版本在 `app/build.gradle.kts` 的 `appVersionName` / `versionCode`；当前 `1.20 / 21`。构建 `assembleDebug assembleRelease lintDebug`，`syncPublishApk` 会把 APK 复制到 `publish/军理刷题-<version>.apk` 并删旧 APK。
- 然后更新 `publish/README.md`，commit/push `publish/`，在 Gitee `junli-quiz-releases` 新建 tag `vX.Y` 的发行版并上传 APK（不要勾选预览版）。网页版本的更新不依赖 Gitee。

## 13. 验证清单（建议每次发布前手动过一遍）

当前项目没有自动化测试；交接前验证项：

- [ ] 首次访问（或清 `localStorage` 后）OOBE 两页正常，能完成同意协议并进入刷题。
- [ ] 刷题：顺序/随机 20/错题本/模拟 100 题 30 分钟入口正常；新练习能选择、提交、自动下一题、产生结果页；题目面板颜色/只读规则正确。
- [ ] 模拟考试交卷后（以及普通练习完成后的结果页）出现「查看题目与答案」；进入后选项不可点击、无提交按钮；上一题/下一题与题目面板可用；返回回到结果页。
- [ ] 搜索输入关键词显示分类 chips，各分类有计数；切分类只显示对应结果，无结果有提示。
- [ ] 设置：自动下一题开关/滑杆/精确输入、存档卡片四开关、清除记录/存档；**不应再出现检查更新/当前版本/更新提醒**。
- [ ] 抽屉：SurinChi 行和「春离安然～」行头像加载正常；点春离安然～只产生按压效果，不跳转、不关闭抽屉；其余菜单正常。
- [ ] 数据迁移：导出 JSON 能被解析；导入弹窗出现；覆盖导入后设置/记录/存档替换；融合导入后记录 attempts/wrongs 累加、同 ID 存档取 updatedAt 较新一份、设置保持本机；非法/不存在题目 ID 被过滤；与 Android 导出文件互导成功。
- [ ] 反馈/题库更新：字段齐全、发送有 loading/成功/失败提示；题库更新附件 ≤5、合计 >10MB 时禁止提交并提示；不把测试内容误发给真实用户（测试期会真实发到作者邮箱）。
- [ ] 响应式：手机宽度、平板宽度、桌面宽度分别检查；设置滑杆可拖不触发返回，设置页其它位置右滑能返回。
- [ ] PWA：正常 HTTPS 地址注册 SW、离线刷新可用、更新后能拿到新版本；查看 DevTools Application → Cache Storage 只剩当前 `CACHE`。
- [ ] 无 console 报错；检查 `localStorage` 数据和导出 JSON 的字段名（`timeSpentMillis`、大写 `mode`）。

浏览器调试建议：

```text
Chrome/Edge: DevTools → Application → Local Storage / Cache Storage / Service Workers
?nosw 关闭 SW 只测源码；带 ?v=... 可用于手动刷新静态资源（但 SW 已是 no-store 网络优先）
```

## 14. 已知限制与后续改进建议

1. **无后端、无账号、无云同步**：仅 localStorage；清站点数据、换浏览器/设备不自动同步，必须手动导出/导入 JSON。localStorage 容量通常约 5MB，当前数据远低于上限，但题库大幅膨胀要评估。
2. **多标签页并发**：没有 `storage` 事件同步；两个标签页同时操作会以后保存的覆盖先前状态。需要避免同时开多个标签页进行答题/导入。
3. **localStorage 写入失败静默**：`saveState()` 的 `try/catch` 吞掉异常；隐私模式/配额满时用户可能不知道保存失败。可增加一次性 toast/错误提示。
4. **题库 ID 迁移**：网页没有 Android `sanitizeQuizSaves()` 那样的启动全量清洗；替换题库时必须保持 ID 稳定或写迁移。
5. **备份融合粒度**：同 ID 存档取 `updatedAt` 较新一份，不是字段级 union；如果希望保留两端作答并集，需要改两端 `mergeQuizSaves` 并同步文档/`formatVersion`。
6. **无自动化测试/无 CI**：靠手动与浏览器自动化；建议后续加 Playwright 覆盖关键路由和数据导入导出（注意 SW 调试用 `?nosw`）。
7. **可访问性**：多数图标按钮有 `aria-label`，但保存行是带 `tabindex=0` 的 `div`，未绑定键盘 Enter/Space；模态框没有完整焦点陷阱；空格/回车导航和读屏体验可改进。
8. **浏览器兼容性**：大量使用 CSS `color-mix()`、`dvh`、`backdrop-filter`、ES modules；不支持 IE，旧浏览器可能退化或布局异常；目标为现代 Chrome/Edge/Safari/Firefox（以及桌面/平板常见版本）。
9. **PWA 更新风险**：改资源后忘记递增 `sw.js` 的 `CACHE` 或新资源未加入 `ASSETS`，老客户端可能用到旧文件/无水缓存；发布 checklist 必看。
10. **FormSubmit**：第三方免费表单，无 SLA、可能限流或政策变化；别名/收件邮箱由作者的 FormSubmit 账号维护。测试会真实发邮件，谨慎反复测试。
11. **更新功能已删除**：网页版没有 Gitee 请求、没有检查更新 UI；如果之后重新加入，需要重新设计并同步 Android/Web 版本策略，不要直接恢复旧代码中的明文邮箱。
12. **致谢**：`assets/chunli.jpg` 为用户提供头像，抽屉行只做点按反馈；如需更多致谢或链接，补数据行但保持无跳转需求时要明确。

## 15. 交接快速清单

- [ ] GitHub 账号 `SurinChi` 对 `SurinChi/junli-quiz` 有写权限；Pages 设置应为 `main` / root。
- [ ] FormSubmit 别名 `fefd9a52529fdb8abd5a26d33ed06ed4` 仍关联作者邮箱且已激活；如需更改只改 `web/js/core.js` 的 `FORM_ENDPOINT`，不要写明文邮箱。
- [ ] 当前 `web` 工作目录和远端 `main` 同步（交接时功能代码 commit `48ae9b2`，文档可能在其后单独提交）。
- [ ] 确认 `web/sw.js` 的 `CACHE` 为当前版本 `junli-web-v6`；下一次改资源时递增。
- [ ] 知悉 Android 端发布走 Gitee `publish/`，网页端发布走 GitHub `web/`；两者数据互通靠 `formatVersion=1` 的 JSON。
- [ ] 如需做进一步 UI 大改，先决定是继续普通 Web/PWA 还是迁移 Mochi Wasm；本交接文档仅覆盖当前普通 Web 版本。

---

维护入口：`web/README.md`（速览）、`web/HANDOVER.md`（本文档）、根目录 `README.md`（Android + 网页版总览）。有疑问先看对应文件里的注释与函数名，再改代码；改完按第 13 节验证。
