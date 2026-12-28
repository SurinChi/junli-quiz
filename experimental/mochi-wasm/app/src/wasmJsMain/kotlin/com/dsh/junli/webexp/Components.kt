package com.dsh.junli.webexp

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiContextMenu
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiSwipeAction
import ui.feice.mochi.list.MochiSwipeRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSurface
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.ios.LocalIosPalette
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import ui.feice.mochi.navigation.MochiLargeTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
fun AppIcon(name: String, tint: Color = MochiTheme.colorScheme.primary, size: androidx.compose.ui.unit.Dp = 22.dp) {
    MochiLucideIcon(name, tint = tint, size = size)
}

@Composable
fun RootScaffold(
    title: String,
    content: @Composable () -> Unit,
) {
    val colors = MochiTheme.colorScheme
    MochiLargeTitleScaffold(
        title = title,
        navigationIcon = {
            MochiBarIconButton(onClick = { Store.returnHash = currentHash(); navigate("#/search") }) {
                AppIcon("search", tint = colors.onSurface)
            }
        },
        actions = {
            MochiBarIconButton(onClick = { Store.drawerOpen = true }) {
                AppIcon("menu", tint = colors.onSurface)
            }
        },
    ) { content() }
}

@Composable
fun DetailScaffold(
    title: String,
    subtitle: String? = null,
    backHash: String,
    actions: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    MochiCompactTitleScaffold(
        title = title,
        subtitle = subtitle,
        navigationIcon = { MochiBackButton(onClick = { navigate(backHash) }) },
        actions = actions,
    ) { content() }
}

fun currentHash(): String = "#/" + Store.route.name + if (Store.route.params.isEmpty()) "" else "/" + Store.route.params.joinToString("/")

@Composable
fun ButtonPrimary(label: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    MochiButton(onClick = onClick, enabled = enabled, style = MochiButtonStyle.ProminentGlass, modifier = modifier.fillMaxWidth()) {
        Text(label)
    }
}

@Composable
fun ButtonGlass(label: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    MochiButton(onClick = onClick, enabled = enabled, style = MochiButtonStyle.Glass, modifier = modifier.fillMaxWidth()) {
        Text(label)
    }
}

/** 对齐 Android 端存档行手势：左滑露出「删除 / 置顶」，长按弹出上下文菜单，行尾仅保留重命名按钮。 */
@Composable
fun SwipeSaveRow(kind: String, save: Any, onClick: () -> Unit) {
    val colors = MochiTheme.colorScheme
    val pinned = Store.isPinned(save)
    val rename = { Store.renameSave(kind, save) }
    val togglePin = { Store.togglePin(kind, save) }
    val delete = { Store.deleteSave(kind, save) }
    MochiSwipeRow(
        actions = listOf(
            MochiSwipeAction(label = "删除", color = colors.error, onClick = delete),
            MochiSwipeAction(label = if (pinned) "取消置顶" else "置顶", color = colors.primary, onClick = togglePin),
        ),
        fullSwipe = false,
        modifier = Modifier.fillMaxWidth(),
    ) {
        MochiContextMenu(
            items = listOf(
                MochiItem(label = "重命名"),
                MochiItem(label = if (pinned) "取消置顶" else "置顶"),
                MochiItem(label = "删除", destructive = true),
            ),
            onItemClick = { index ->
                when (index) {
                    0 -> rename()
                    1 -> togglePin()
                    else -> delete()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            SaveRow(kind, save, onClick, rename)
        }
    }
}

@Composable
fun SaveRow(kind: String, save: Any, onClick: () -> Unit, onRename: () -> Unit) {
    val colors = MochiTheme.colorScheme
    val name = Store.saveDisplayName(save)
    val pinned = Store.isPinned(save)
    val meta = Store.saveMeta(kind, save)
    val fraction = Store.saveFraction(kind, save)
    Box(modifier = Modifier.fillMaxWidth()) {
        MochiListRow(
            title = name,
            value = meta.ifEmpty { null },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (pinned) Text("置顶", style = MochiTheme.textStyles.footnote, color = colors.primary)
                    MochiIconButton(onClick = onRename, style = MochiButtonStyle.Text, size = 34.dp) {
                        AppIcon("pen-line", tint = colors.primary, size = 19.dp)
                    }
                }
            },
            chevron = true,
            onClick = onClick,
        )
        if (Store.state.settings.saveCardShowProgress) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.BottomCenter)
                    .background(colors.primary.copy(alpha = 0.16f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .background(colors.primary),
                )
            }
        }
    }
}

@Composable
fun OptionCard(
    letter: String,
    text: String,
    selected: Boolean,
    correct: Boolean,
    wrong: Boolean,
    dim: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val palette = LocalIosPalette.current
    val container = when {
        correct -> palette.green.copy(alpha = 0.16f)
        wrong -> colors.error.copy(alpha = 0.14f)
        selected -> colors.primary.copy(alpha = 0.14f)
        else -> colors.surfaceContainerLow
    }
    val labelBackground = when {
        correct -> palette.green
        wrong -> colors.error
        selected -> colors.primary
        else -> colors.surfaceContainerHighest
    }
    val labelColor = if (correct || wrong || selected) Color.White else colors.onSurfaceVariant
    MochiSurface(
        onClick = onClick.takeIf { enabled },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = MochiTheme.shapes.large,
        color = container,
        contentColor = colors.onSurface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(30.dp).clip(CircleShape).background(labelBackground),
                contentAlignment = Alignment.Center,
            ) {
                Text(letter, style = styles.footnote, color = labelColor)
            }
            Spacer(Modifier.width(12.dp))
            Text(text, style = styles.body, color = colors.onSurface, modifier = Modifier.weight(1f))
            if (correct) {
                AppIcon("circle-check", tint = palette.green, size = 22.dp)
            } else if (wrong) {
                AppIcon("circle-x", tint = colors.error, size = 22.dp)
            }
        }
    }
}

@Composable
fun FeedbackCard(status: String, accent: Color, detail: String) {
    val colors = MochiTheme.colorScheme
    MochiListSection {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(26.dp).clip(CircleShape).background(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        when (status) {
                            "回答正确" -> "✓"
                            "回答错误" -> "×"
                            else -> "i"
                        },
                        style = MochiTheme.textStyles.footnote,
                        color = Color.White,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(status, style = MochiTheme.textStyles.titleMedium, color = accent)
            }
            if (detail.isNotEmpty()) {
                Text(detail, style = MochiTheme.textStyles.body, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}

/** 达到该宽度（平板横屏 / 桌面窗口）时，题目面板改为停靠在答题区右侧。 */
val WIDE_QUESTION_MIN_WIDTH: Dp = 768.dp

/**
 * 题目面板主体：标题 + 图例 + 题号网格。
 * 与 Android 端 QuestionPanelContent 一致，使用 LazyVerticalGrid 懒加载（题目多时可正常滑动），打开时定位到当前题。
 */
@Composable
private fun ColumnScope.QuestionPanelBody(
    questions: List<Question>,
    cells: List<Triple<String, Color, Boolean>>,
    legend: String,
    currentIndex: Int,
    visible: Boolean,
    followCurrent: Boolean,
    onJump: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val colors = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val gridState = rememberLazyGridState()

    // 打开面板时定位到当前题（对齐 Android）：首次布局前直接定位；
    // 宽屏停靠时面板不会自动关闭，答到可视区之外的题号时平滑滚过去追上当前题。
    // 只用一个效果驱动滚动，避免 scrollToItem 与 animateScrollToItem 并发。
    LaunchedEffect(visible, currentIndex) {
        if (!visible || questions.isEmpty()) return@LaunchedEffect
        val target = currentIndex.coerceIn(0, questions.lastIndex)
        val info = gridState.layoutInfo.visibleItemsInfo
        when {
            info.isEmpty() || info.none { it.index == target } ->
                if (followCurrent && info.isNotEmpty()) gridState.animateScrollToItem(target)
                else gridState.scrollToItem(target)
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("题目面板", style = styles.titleLarge, color = colors.onSurface, modifier = Modifier.weight(1f))
        MochiButton(
            onClick = onClose,
            style = MochiButtonStyle.Glass,
            minHeight = 36.dp,
            contentPadding = PaddingValues(horizontal = 14.dp),
        ) {
            Text("关闭")
        }
    }
    Text(
        legend,
        style = styles.footnote,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
    )
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(5),
        modifier = Modifier.fillMaxWidth().weight(1f),
        contentPadding = PaddingValues(bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(questions, key = { _, question -> question.id }) { idx, _ ->
            val (label, bg, isCurrent) = cells.getOrNull(idx) ?: Triple("", colors.surfaceContainerHighest, false)
            val fg = if (bg.alpha > 0.85f) Color.White else colors.onSurfaceVariant
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(MochiTheme.shapes.medium)
                    .background(bg)
                    .then(if (isCurrent) Modifier.border(2.dp, colors.secondary, MochiTheme.shapes.medium) else Modifier)
                    .clickable { onJump(idx) },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${idx + 1}", style = styles.footnote, color = fg)
                    Text(label, style = styles.footnote, color = fg.copy(alpha = 0.82f))
                }
            }
        }
    }
}

@Composable
fun QuestionPanelSheet(
    questions: List<Question>,
    cells: List<Triple<String, Color, Boolean>>,
    legend: String,
    currentIndex: Int,
    onJump: (Int) -> Unit,
) {
    val state = rememberMochiSheetState(detents = listOf(MochiSheetDetent.Large), initial = MochiSheetDetent.Large)
    LaunchedEffect(Store.sheetVisible) { if (Store.sheetVisible) state.show() else state.hide() }
    MochiSheet(state = state, onDismiss = { Store.sheetVisible = false }) {
        Column(modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 20.dp)) {
            QuestionPanelBody(
                questions = questions,
                cells = cells,
                legend = legend,
                currentIndex = currentIndex,
                visible = Store.sheetVisible,
                followCurrent = false,
                onJump = { idx -> onJump(idx); Store.sheetVisible = false; state.hide() },
                onClose = { Store.sheetVisible = false; state.hide() },
            )
        }
    }
}

/** 宽屏停靠在答题区右侧的题目面板（可关闭，关闭后由顶栏「题目」按钮重新打开）。 */
@Composable
fun QuestionPanelPane(
    questions: List<Question>,
    cells: List<Triple<String, Color, Boolean>>,
    legend: String,
    currentIndex: Int,
    visible: Boolean,
    onJump: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MochiTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(colors.surfaceContainerLowest)
            .drawBehind {
                drawLine(
                    color = colors.outlineVariant.copy(alpha = 0.6f),
                    start = Offset(0f, 0f),
                    end = Offset(0f, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(start = 16.dp, end = 16.dp, top = 20.dp),
    ) {
        QuestionPanelBody(
            questions = questions,
            cells = cells,
            legend = legend,
            currentIndex = currentIndex,
            visible = visible,
            followCurrent = true,
            onJump = onJump,
            onClose = onClose,
        )
    }
}

/**
 * 宽屏答题布局：答题区在左、题目面板停靠在右侧；关闭面板时答题区平滑铺满。
 * 窄屏直接显示 [content]，题目面板仍走底部的 [QuestionPanelSheet]。
 */
@Composable
fun ResponsiveQuestionLayout(
    wide: Boolean,
    panelShown: Boolean,
    panelWidth: Dp,
    content: @Composable () -> Unit,
    panel: @Composable () -> Unit,
) {
    if (!wide) {
        content()
        return
    }
    val inset by animateDpAsState(
        targetValue = if (panelShown) panelWidth else 0.dp,
        animationSpec = tween(260),
        label = "questionPanelInset",
    )
    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().padding(end = inset)) { content() }
        AnimatedVisibility(
            visible = panelShown,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(tween(260)) { width -> width } + fadeIn(tween(180)),
            exit = slideOutHorizontally(tween(220)) { width -> width } + fadeOut(tween(160)),
        ) {
            panel()
        }
    }
}

@Composable
fun MenuDrawer() {
    val colors = MochiTheme.colorScheme
    val scope = rememberCoroutineScope()
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }
    // 对齐 Android 端 MenuDrawer：遮罩淡入淡出，抽屉从右侧滑入滑出
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = Store.drawerOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(interactionSource = scrimInteraction, indication = null) { Store.drawerOpen = false },
            )
        }
        AnimatedVisibility(
            visible = Store.drawerOpen,
            enter = slideInHorizontally { width -> width } + fadeIn(),
            exit = slideOutHorizontally { width -> width } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(320.dp)
                    .clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp))
                    .background(colors.surfaceContainerLowest)
                    .padding(horizontal = 16.dp, vertical = 22.dp)
                    .verticalScroll(rememberScrollState())
                    .clickable(interactionSource = panelInteraction, indication = null) {},
            ) {
            MochiListSection {
                MochiListRow(
                    title = "SurinChi",
                    leading = { Box(Modifier.size(48.dp).clip(CircleShape).background(colors.primary.copy(alpha = 0.2f))) },
                    leadingStyle = ui.feice.mochi.list.MochiListLeadingStyle.Tile,
                    leadingSize = 48.dp,
                    chevron = true,
                    onClick = { Store.drawerOpen = false; openExternal("https://surinchi.github.io") },
                )
                MochiListRow(
                    title = "春离安然～",
                    leading = { Box(Modifier.size(48.dp).clip(CircleShape).background(colors.secondary.copy(alpha = 0.2f))) },
                    leadingStyle = ui.feice.mochi.list.MochiListLeadingStyle.Tile,
                    leadingSize = 48.dp,
                    onClick = {},
                )
                MochiListRow(title = "设置", leading = { AppIcon("settings") }, chevron = true, onClick = {
                    Store.returnHash = currentHash(); Store.drawerOpen = false; navigate("#/settings")
                })
                MochiListRow(title = "题库更新", leading = { AppIcon("refresh-cw") }, chevron = true, onClick = {
                    Store.returnHash = currentHash(); Store.drawerOpen = false; navigate("#/bankUpdate")
                })
                MochiListRow(title = "反馈", leading = { AppIcon("mail") }, chevron = true, onClick = {
                    Store.returnHash = currentHash(); Store.drawerOpen = false; navigate("#/feedback")
                })
                MochiListRow(title = "开源软件许可", leading = { AppIcon("info") }, chevron = true, onClick = {
                    Store.returnHash = currentHash(); Store.drawerOpen = false; navigate("#/licenses")
                })
                MochiListRow(title = "用户协议", leading = { AppIcon("lock") }, chevron = true, onClick = {
                    Store.returnHash = currentHash(); Store.drawerOpen = false; navigate("#/agreement")
                })
                if (isAndroidUserAgent()) {
                    MochiListRow(
                        title = if (Store.androidDownloadBusy) "正在获取 Android 版本…" else "下载Android端",
                        leading = { AppIcon("download") },
                        chevron = true,
                        onClick = { Store.downloadAndroid(scope) },
                    )
                }
                MochiListRow(title = "切回旧版", leading = { AppIcon("history") }, chevron = true, onClick = {
                    Store.drawerOpen = false
                    openLegacySite()
                })
            }
            }
        }
    }
}

/** 对话框里的单行输入：打开自动聚焦并全选，回车提交，校验失败时在输入框下方显示错误（对齐旧版 inputDialog）。 */
@Composable
private fun DialogInputField(
    initial: String,
    maxLength: Int,
    placeholder: String,
    error: String?,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val colors = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val focusRequester = remember { FocusRequester() }
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    LaunchedEffect(Unit) {
        for (attempt in 0 until 4) {
            delay(if (attempt == 0) 80 else 100)
            if (runCatching { focusRequester.requestFocus() }.isSuccess) break
        }
    }
    LaunchedEffect(initial) {
        if (initial != value.text) {
            value = TextFieldValue(initial, TextRange(0, initial.length))
        }
    }
    val container = when {
        error != null -> colors.error.copy(alpha = 0.12f)
        colors.isDark -> Color.White.copy(alpha = 0.08f)
        else -> Color.Black.copy(alpha = 0.05f)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clip(RoundedCornerShape(25.dp))
                .background(container)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.text.isEmpty()) {
                Text(placeholder, style = styles.body, color = colors.onSurfaceVariant.copy(alpha = 0.7f))
            }
            BasicTextField(
                value = value,
                onValueChange = { v ->
                    val text = v.text.take(maxLength)
                    val next = if (text == v.text) v else TextFieldValue(
                        text,
                        TextRange(minOf(v.selection.start, text.length), minOf(v.selection.end, text.length)),
                    )
                    val old = value.text
                    value = next
                    if (text != old) onValueChange(text)
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                singleLine = true,
                textStyle = styles.body.copy(color = colors.onSurface),
                cursorBrush = SolidColor(if (error != null) colors.error else colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
            )
        }
        if (error != null) {
            Text(
                error,
                style = styles.footnote,
                color = colors.error,
                modifier = Modifier.padding(start = 12.dp, top = 6.dp),
            )
        }
    }
}

@Composable
fun DialogHost() {
    val spec = Store.dialog
    // 关闭后保留上一份内容，让 MochiDialog 走完自带的收起动画（visible 变为 false 时仍需要标题 / 按钮）
    var lastSpec by remember { mutableStateOf<DialogSpec?>(null) }
    if (spec != null) lastSpec = spec
    val current = spec ?: lastSpec ?: return
    val fields = current.actions.map { action ->
        MochiDialogAction(
            label = action.label,
            role = action.role,
            enabled = action.enabled,
            onClick = action.onClick,
        )
    }
    val immutable = persistentListOf(*fields.toTypedArray())
    MochiDialog(
        visible = spec != null,
        onDismissRequest = {
            if (Store.dialog != null && !Store.consumeSuppressDismiss() && current.actions.any { it.role == MochiDialogActionRole.Cancel }) {
                Store.dismissDialog()
            }
        },
        title = current.title,
        message = current.message,
        actions = immutable,
        content = if (current.inputInitial != null || current.extraNote != null) {
            {
                if (current.inputInitial != null) {
                    DialogInputField(
                        initial = current.inputInitial!!,
                        maxLength = current.inputMaxLength,
                        placeholder = current.inputPlaceholder ?: "",
                        error = if (Store.inputErrorVisible && !current.inputValidate(current.inputInitial!!)) current.inputError else null,
                        onValueChange = { Store.updateDialogInput(it) },
                        onDone = { Store.submitDialogInput() },
                    )
                }
                if (current.extraNote != null) {
                    Text(current.extraNote!!, style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurfaceVariant)
                }
                if (current.extraNote2 != null) {
                    Text(current.extraNote2!!, style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
                }
            }
        } else null,
    )
}

@Composable
fun ToastHost() {
    val message = Store.toast
    // 退场期间仍显示最后一条文案，避免淡出时文字先消失
    var shown by remember { mutableStateOf("") }
    if (message != null) shown = message
    val offset = with(LocalDensity.current) { 12.dp.roundToPx() }
    Box(modifier = Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { offset },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { offset },
        ) {
            MochiSurface(shape = RoundedCornerShape(28.dp), color = Color(0xFF141418).copy(alpha = 0.9f)) {
                Text(shown, style = MochiTheme.textStyles.footnote, color = Color.White, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
            }
        }
    }
}
