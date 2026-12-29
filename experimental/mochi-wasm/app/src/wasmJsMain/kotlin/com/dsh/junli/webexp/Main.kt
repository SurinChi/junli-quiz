package com.dsh.junli.webexp

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.browser.window
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiTabBarDefaults
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.ios.MochiIosTheme
import ui.feice.mochi.navigation.MochiTabScaffold
import ui.feice.mochi.navigation.rememberMochiTabScaffoldState
import ui.feice.mochi.platform.MochiViewport
import ui.feice.mochi.platform.loadWebResource
import ui.feice.mochi.platform.preloadWebResources
import ui.feice.mochi.platform.readBundledResource
import ui.feice.mochi.theme.MochiTextStyles
import ui.feice.mochi.theme.defaultTextStyles

// 只预加载运行时真正会用到的资源；lucide-index / lucide-zh 仅用于图标目录搜索，本应用不调用 MochiLucide.preload()
private val startupResources = listOf(
    "mochi-icons/lucide.txt",
    "mochi-icons/lucide-aliases.txt",
    "files/font/noto_sans.ttf",
    "font/noto_sans_common.ttf",
)

private fun variableSans(): FontFamily = FontFamily(
    listOf(400, 500, 600, 700).map { weight ->
        Font(
            identity = "noto_sans-$weight",
            getData = { readBundledResource("files/font/noto_sans.ttf") },
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

private fun appTextStyles(): MochiTextStyles {
    val sans = variableSans()
    return with(defaultTextStyles()) {
        copy(
            displayLarge = displayLarge.copy(fontFamily = sans),
            displayMedium = displayMedium.copy(fontFamily = sans),
            displaySmall = displaySmall.copy(fontFamily = sans),
            headlineLarge = headlineLarge.copy(fontFamily = sans),
            headlineMedium = headlineMedium.copy(fontFamily = sans),
            headlineSmall = headlineSmall.copy(fontFamily = sans),
            titleLarge = titleLarge.copy(fontFamily = sans),
            titleMedium = titleMedium.copy(fontFamily = sans),
            titleSmall = titleSmall.copy(fontFamily = sans),
            bodyLarge = bodyLarge.copy(fontFamily = sans),
            bodyMedium = bodyMedium.copy(fontFamily = sans),
            bodySmall = bodySmall.copy(fontFamily = sans),
            labelLarge = labelLarge.copy(fontFamily = sans),
            labelMedium = labelMedium.copy(fontFamily = sans),
            labelSmall = labelSmall.copy(fontFamily = sans),
            largeTitle = largeTitle.copy(fontFamily = sans),
            navTitle = navTitle.copy(fontFamily = sans),
            body = body.copy(fontFamily = sans),
            subhead = subhead.copy(fontFamily = sans),
            footnote = footnote.copy(fontFamily = sans),
        )
    }
}

fun main() {
    MainScope().launch {
        // 与 Android MainActivity.onCreate 一致：加载题库前先把上次下载好的 staged 题库提升为 active
        promoteStagedBank()
        // 字体 / 图标与题库 JSON 并行等待（index.html 在解析时已提前发起这些请求）
        coroutineScope {
            launch { preloadWebResources(startupResources) }
            launch { loadBank() }
        }
        Store.state = loadAppState()
        Store.announcementVisible = Store.state.onboarded && localStorageGet(ANNOUNCEMENT_SEEN_KEY) != APP_VERSION
        Store.prepareBankNotice()
        // 启动后台静默检查：只下载到 staged，下次打开才生效，不阻塞首屏
        if (Store.state.settings.bankUpdateMode != "never") {
            launch { runCatching { checkBankUpdate(Bank) }.onSuccess { if (it != null) Store.commit(false) } }
        }
        Store.route = parseRoute()
        window.addEventListener("hashchange", { Store.route = parseRoute() })
        MochiViewport("mochi") {
            MochiIosTheme(pureBlackDark = false, textStyles = appTextStyles()) {
                LoadCommonHanzi()
                QuizApp()
            }
        }
    }
}

@Composable
private fun LoadCommonHanzi() {
    val resolver = LocalFontFamilyResolver.current
    LaunchedEffect(resolver) {
        val bytes = loadWebResource("font/noto_sans_common.ttf")
        resolver.preload(FontFamily(Font(identity = "noto_sans_common", getData = { bytes })))
    }
}

private fun detailDepth(route: Route?): Int = when (route?.name) {
    null, "practice", "knowledge", "terms" -> 0
    "mode" -> 1
    "quiz", "result" -> 2
    "review" -> 3
    "knowledgeRun", "termRun" -> 1
    "search", "licenses", "agreement", "settings", "feedback", "bankUpdate" -> 1
    else -> 0
}

@Composable
private fun QuizApp() {
    LaunchedEffect(Unit) {
        while (true) { delay(200); Store.tick() }
    }
    LaunchedEffect(Store.route) {
        Store.syncTiming()
        // 与旧版 cleanupScreen 一致：换页时关闭抽屉 / 面板，并清掉名词解释的展开状态
        Store.drawerOpen = false
        Store.sheetVisible = false
        if (Store.route.name != "termRun") Store.revealedTermId = null
    }

    if (!Store.state.onboarded) {
        OnboardingScreen()
        return
    }

    val r = Store.route
    val rootTab = when (r.name) {
        "practice" -> 0
        "knowledge" -> 1
        "terms" -> 2
        else -> null
    }
    // 与 Android 端一致：停留在二级页面时记住上次的一级标签，返回时标签页不会先跳回「刷题」再切回来
    var lastRootTab by remember { mutableStateOf(rootTab ?: 0) }
    LaunchedEffect(rootTab) { if (rootTab != null) lastRootTab = rootTab }
    val tabIndex = rootTab ?: lastRootTab
    val tabs = remember {
        persistentListOf(
            MochiTabItem("刷题") { tint -> AppIcon("square-pen", tint = tint) },
            MochiTabItem("速记") { tint -> AppIcon("star", tint = tint) },
            MochiTabItem("名词") { tint -> AppIcon("list", tint = tint) },
        )
    }
    val tabState = rememberMochiTabScaffoldState(initialIndex = tabIndex)
    LaunchedEffect(tabIndex) { if (tabState.selectedIndex != tabIndex) tabState.select(tabIndex) }

    // 对齐 Android 端 QuizApp：所有一级标签共用同一个 target（null），切换标签仍由 MochiTabScaffold 自带过渡；
    // 进入没有底部导航栏的二级页面时，用 iOS 风格的横向侧推（更深层级 / 同级前进从右推入，返回反向）。
    val secondaryTarget: Route? = if (rootTab != null) null else r

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = secondaryTarget,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val enteringDetail = targetState != null &&
                    (initialState == null || detailDepth(targetState) >= detailDepth(initialState))
                if (enteringDetail) {
                    (slideInHorizontally { fullWidth -> fullWidth } + fadeIn()) togetherWith
                        (slideOutHorizontally { fullWidth -> -fullWidth / 3 } + fadeOut())
                } else {
                    (slideInHorizontally { fullWidth -> -fullWidth / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { fullWidth -> fullWidth } + fadeOut())
                }
            },
            label = "screenPush",
        ) { target ->
            if (target == null) {
                MochiTabScaffold(
                    items = tabs,
                    state = tabState,
                    behavior = MochiTabBarDefaults.iconOnlyBehavior(selectedLabelOnly = true),
                    collapseOnScroll = false,
                    onSelect = { index ->
                        navigate(when (index) { 1 -> "#/knowledge"; 2 -> "#/terms"; else -> "#/practice" })
                    },
                ) { index ->
                    when (index) {
                        1 -> KnowledgeListScreen()
                        2 -> TermListScreen()
                        else -> PracticeScreen()
                    }
                }
            } else {
                when (target.name) {
                    "mode" -> ModeSavesScreen(target.params.firstOrNull() ?: Text.MODE_SEQUENTIAL)
                    "quiz" -> QuizScreen(target.params.firstOrNull() ?: "")
                    "result" -> ResultScreen(target.params.firstOrNull() ?: "")
                    "review" -> ReviewScreen(target.params.firstOrNull() ?: "")
                    "knowledgeRun" -> KnowledgeRunScreen(target.params.firstOrNull() ?: "")
                    "termRun" -> TermRunScreen(target.params.firstOrNull() ?: "")
                    "search" -> SearchScreen()
                    "settings" -> SettingsScreen()
                    "licenses" -> LicensesScreen()
                    "agreement" -> AgreementScreen()
                    "feedback" -> FeedbackScreen()
                    "bankUpdate" -> BankUpdateScreen()
                    else -> PracticeScreen()
                }
            }
        }
        MenuDrawer()
        DialogHost()
        AnnouncementHost()
        BankNoticeHost()
        ToastHost()
    }
}
