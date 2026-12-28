package com.dsh.junli.webexp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiSurface
import ui.feice.mochi.basic.Text
import ui.feice.mochi.ios.LocalIosPalette
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun PracticeScreen() {
    val colors = MochiTheme.colorScheme
    RootScaffold("刷题") {
        MochiListSection(header = "练习模式") {
            for (mode in Text.modeOrder) {
                val count = Store.state.quizSaves.count { it.mode == mode }
                MochiListRow(
                    title = Text.modeTitle(mode),
                    value = "$count",
                    leading = { AppIcon(Text.modeGlyph(mode)) },
                    chevron = true,
                    onClick = { navigate("#/mode/$mode") },
                )
            }
        }
    }
}

@Composable
fun ModeSavesScreen(mode: String) {
    val saves = sortSaves(Store.state.quizSaves.filter { it.mode == mode })
    DetailScaffold(Text.modeTitle(mode), Text.modeSubtitle(mode), "#/practice") {
        ButtonPrimary(
            label = if (mode == Text.MODE_EXAM) "新考试" else "新练习",
            onClick = { Store.startNewQuizSave(mode) },
        )
        if (saves.isEmpty()) {
            MochiEmptyState(title = "还没有存档", message = "点击上方按钮开始${Text.modeTitle(mode)}。")
        } else {
            MochiListSection(header = "存档") {
                saves.forEach { save -> SwipeSaveRow("quiz", save) { Store.openQuizSave(save.id) } }
            }
        }
    }
}

@Composable
fun QuizScreen(id: String) {
    val save = Store.findQuizSave(id)
    if (save == null) {
        LaunchedEffect(id) { navigate("#/practice") }
        return
    }
    if (save.completed) {
        LaunchedEffect(id) { navigate("#/result/$id") }
        return
    }
    if (save.mode == Text.MODE_EXAM && (save.deadlineEpochMs ?: Long.MAX_VALUE) <= currentTimeMillis()) {
        LaunchedEffect(id) { Store.submitExamSave(save, true) }
        return
    }
    val q = Store.currentQuizQuestion(save)
    if (q == null) {
        LaunchedEffect(id) { navigate("#/mode/${save.mode}") }
        return
    }
    val colors = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val palette = LocalIosPalette.current
    val isExam = save.mode == Text.MODE_EXAM
    val total = save.questionIds.size
    val idx = save.index.coerceIn(0, total - 1)
    val chosen = save.answers[q.id] ?: emptyList()
    val submitted = !isExam && save.submittedIds.contains(q.id)
    val correct = submitted && Text.sameSet(chosen, q.answers)
    val progress = if (total == 0) 0f else (idx + 1).toFloat() / total
    val isLast = idx >= total - 1
    val examTick = Store.examRemain
    val remain = if (isExam) {
        val current = max(0L, (save.deadlineEpochMs ?: 0L) - currentTimeMillis())
        if (examTick in current..current + 500L) examTick else current
    } else 0L

    val questions = save.questionIds.mapNotNull { Bank.qById[it] }
    val cells = questions.map { question ->
        val c = save.answers[question.id] ?: emptyList()
        val sel = c.isNotEmpty()
        val sub = !isExam && save.submittedIds.contains(question.id)
        val correctCell = sub && Text.sameSet(c, question.answers)
        val bg = when {
            isExam -> if (sel) colors.primary.copy(alpha = 0.16f) else colors.surfaceContainerHighest
            sub -> if (correctCell) palette.green else colors.error
            else -> colors.surfaceContainerHighest
        }
        val label = when {
            isExam -> if (sel) "已选" else "未答"
            sub -> if (correctCell) "对" else "错"
            else -> "未做"
        }
        Triple(label, bg, false)
    }.toMutableList()
    if (idx in cells.indices) cells[idx] = Triple(cells[idx].first, cells[idx].second, true)
    val legend = if (isExam) "灰未答 · 蓝底已选 · 金圈当前" else "绿对 · 红错 · 灰未做 · 金圈当前"
    val jumpTo = { target: Int ->
        save.index = target
        save.updatedAt = currentTimeMillis()
        Store.commit()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth >= WIDE_QUESTION_MIN_WIDTH
        val panelWidth = if (maxWidth >= 1120.dp) 360.dp else 320.dp
        val dockShown = Store.dockPanelShown
        // 从窄屏拉到宽屏时收起残留的底部面板状态
        LaunchedEffect(wide) { if (wide) Store.sheetVisible = false }
        ResponsiveQuestionLayout(
            wide = wide,
            panelShown = dockShown,
            panelWidth = panelWidth,
            content = {
                Box(modifier = Modifier.fillMaxSize()) {
                    DetailScaffold(
                        title = Text.modeTitle(save.mode),
                        subtitle = "第 ${idx + 1} 题 / 共 $total 题" + if (isExam) " · 剩余 ${Text.clock(remain)}" else "",
                        backHash = "#/mode/${save.mode}",
                        actions = {
                            MochiBarButton(text = "题目", onClick = {
                                Store.autoUntil = 0L
                                if (wide) Store.setDockPanelShown(!Store.dockPanelShown) else Store.sheetVisible = true
                            })
                        },
                    ) {
                        MochiProgressBar(progress = progress, modifier = Modifier.fillMaxWidth(), height = 6.dp)
                        Text(q.stem, style = styles.titleMedium, color = colors.onSurface)
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            q.options.forEachIndexed { i, text ->
                                OptionCard(
                                    letter = ('A'.code + i).toChar().toString(),
                                    text = text,
                                    selected = !submitted && chosen.contains(i),
                                    correct = !isExam && submitted && q.answers.contains(i),
                                    wrong = !isExam && submitted && chosen.contains(i) && !q.answers.contains(i),
                                    dim = !isExam && submitted && !q.answers.contains(i) && !chosen.contains(i),
                                    enabled = isExam || !submitted,
                                    onClick = { Store.selectOption(i) },
                                )
                            }
                        }
                        if (submitted) {
                            FeedbackCard(
                                status = if (correct) "回答正确" else "回答错误",
                                accent = if (correct) palette.green else colors.error,
                                detail = buildString {
                                    append("正确答案：${Text.letters(q.answers)}")
                                    if (correct && Store.autoUntil > 0L) {
                                        val countdown = max(1, ((Store.autoRemain + 999) / 1000).toInt())
                                        append(" · $countdown 秒后自动下一题")
                                    }
                                },
                            )
                        }
                        if (isExam) {
                            Text("考试进行中不显示对错；交卷后统一记录。", style = styles.footnote, color = colors.onSurfaceVariant)
                        } else if (!submitted && Store.state.settings.instantSubmit) {
                            Text("已开启「取消二次确认」，选中答案即提交。", style = styles.footnote, color = colors.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(76.dp))
                    }

                    MochiSurface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        shape = MochiTheme.shapes.extraLarge,
                        color = colors.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MochiButton(
                                onClick = { Store.previousQuestion() },
                                enabled = idx > 0,
                                style = MochiButtonStyle.Glass,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.weight(1f),
                            ) { Text("上一题") }
                            when {
                                isExam -> {
                                    MochiButton(
                                        onClick = { Store.nextQuestion() },
                                        enabled = !isLast,
                                        style = MochiButtonStyle.Glass,
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) { Text("下一题") }
                                    MochiButton(
                                        onClick = { Store.askSubmitExam() },
                                        style = MochiButtonStyle.ProminentGlass,
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.weight(1.15f),
                                    ) { Text("交卷") }
                                }
                                !submitted -> {
                                    MochiButton(
                                        onClick = { Store.nextQuestion() },
                                        enabled = !isLast,
                                        style = MochiButtonStyle.Glass,
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) { Text("下一题") }
                                    if (!Store.state.settings.instantSubmit) {
                                        MochiButton(
                                            onClick = { Store.submitCurrentAnswer() },
                                            enabled = chosen.isNotEmpty(),
                                            style = MochiButtonStyle.ProminentGlass,
                                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier.weight(1.15f),
                                        ) { Text("提交") }
                                    }
                                }
                                else -> {
                                    MochiButton(
                                        onClick = { if (isLast) Store.finishPracticeSave(save) else Store.nextQuestion() },
                                        style = MochiButtonStyle.ProminentGlass,
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                                        modifier = Modifier.weight(1.9f),
                                    ) { Text(if (isLast) "查看结果" else "下一题") }
                                }
                            }
                        }
                    }
                }
            },
            panel = {
                QuestionPanelPane(
                    questions = questions,
                    cells = cells,
                    legend = legend,
                    currentIndex = idx,
                    visible = dockShown,
                    onJump = { jumpTo(it) },
                    onClose = { Store.setDockPanelShown(false) },
                    modifier = Modifier.width(panelWidth),
                )
            },
        )
        // 底部题目面板始终保留在组合中（宽屏时仅隐藏），避免窗口跨断点缩放时直接卸载正在动画的 MochiSheet
        QuestionPanelSheet(
            questions = questions,
            cells = cells,
            legend = legend,
            currentIndex = idx,
            onJump = { jumpTo(it) },
        )
    }
}

@Composable
fun ResultScreen(id: String) {
    val save = Store.findQuizSave(id)
    if (save == null || !save.completed) {
        LaunchedEffect(id) { navigate("#/practice") }
        return
    }
    val colors = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val palette = LocalIosPalette.current
    val total = save.questionIds.size
    val correct = Store.quizSaveCorrect(save)
    val answered = Store.quizSaveAnswered(save)
    val wrong = (answered - correct).coerceAtLeast(0)
    val unanswered = (total - answered).coerceAtLeast(0)
    val pct = if (total == 0) 0 else (correct * 100.0 / total).roundToInt()
    val isExam = save.mode == Text.MODE_EXAM
    val accent = when { pct >= 80 -> palette.green; pct >= 60 -> palette.orange; else -> palette.red }
    val message = when {
        pct >= 90 -> "非常优秀"
        pct >= 75 -> "表现不错"
        pct >= 60 -> "继续加油"
        else -> "还需复习"
    }
    val detail = when {
        isExam && save.autoSubmitted -> "考试时间到，已自动交卷。"
        isExam -> "模拟考试已完成。"
        else -> "练习已完成。"
    }

    DetailScaffold(
        title = if (isExam) "考试结果" else "练习结果",
        subtitle = null,
        backHash = "#/mode/${save.mode}",
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            MochiProgressRing(progress = pct / 100f, size = 212.dp, strokeWidth = 12.dp, color = accent) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$correct", style = styles.displayLarge, color = colors.onSurface)
                    Text("/ $total 题", style = styles.footnote, color = colors.onSurfaceVariant)
                }
            }
        }
        Text(message, style = styles.titleLarge.copy(textAlign = TextAlign.Center), color = colors.onSurface, modifier = Modifier.fillMaxWidth())
        Text("正确率 $pct% · $detail", style = styles.subhead.copy(textAlign = TextAlign.Center), color = colors.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
        MochiListSection {
            MochiListRow(title = "答对", value = "$correct 题")
            MochiListRow(title = "答错", value = "$wrong 题")
            MochiListRow(title = "未答", value = "$unanswered 题")
        }
        ButtonGlass("查看题目与答案") { navigate("#/review/$id") }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ButtonPrimary(
                label = "再来一次",
                onClick = { Store.startNewQuizSave(save.mode) },
            )
            ButtonGlass("返回存档") { navigate("#/mode/${save.mode}") }
        }
    }
}

@Composable
fun ReviewScreen(id: String) {
    val save = Store.findQuizSave(id)
    if (save == null || !save.completed) {
        LaunchedEffect(id) { navigate("#/practice") }
        return
    }
    val list = save.questionIds.mapNotNull { Bank.qById[it] }
    if (list.isEmpty()) {
        LaunchedEffect(id) { navigate("#/result/$id") }
        return
    }
    // 与旧版一致：进入回顾时定位到作答页最后停留的题目
    LaunchedEffect(id) { Store.reviewIndex = (save.index).coerceIn(0, list.lastIndex) }
    val idx = Store.reviewIndex.coerceIn(0, list.lastIndex)
    val q = list[idx]
    val isExam = save.mode == Text.MODE_EXAM
    val colors = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val palette = LocalIosPalette.current
    val chosen = save.answers[q.id] ?: emptyList()
    val counted = chosen.isNotEmpty() && (isExam || save.submittedIds.contains(q.id))
    val correct = counted && Text.sameSet(chosen, q.answers)
    val progress = (idx + 1).toFloat() / list.size

    val cells = list.map { question ->
        val c = save.answers[question.id] ?: emptyList()
        val cnt = c.isNotEmpty() && (isExam || save.submittedIds.contains(question.id))
        val ok = cnt && Text.sameSet(c, question.answers)
        Triple(
            when { !cnt -> "未答"; ok -> "对"; else -> "错" },
            when { ok -> palette.green; cnt -> colors.error; else -> colors.surfaceContainerHighest },
            false,
        )
    }.toMutableList()
    if (idx in cells.indices) cells[idx] = Triple(cells[idx].first, cells[idx].second, true)
    val legend = "绿对 · 红错 · 灰未答 · 金圈当前（只读）"

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth >= WIDE_QUESTION_MIN_WIDTH
        val panelWidth = if (maxWidth >= 1120.dp) 360.dp else 320.dp
        val dockShown = Store.dockPanelShown
        LaunchedEffect(wide) { if (wide) Store.sheetVisible = false }
        ResponsiveQuestionLayout(
            wide = wide,
            panelShown = dockShown,
            panelWidth = panelWidth,
            content = {
                Box(modifier = Modifier.fillMaxSize()) {
                    DetailScaffold(
                        title = if (isExam) "考试回顾" else "题目回顾",
                        subtitle = "第 ${idx + 1} 题 / 共 ${list.size} 题 · 只读",
                        backHash = "#/result/$id",
                        actions = {
                            MochiBarButton(text = "题目", onClick = {
                                if (wide) Store.setDockPanelShown(!Store.dockPanelShown) else Store.sheetVisible = true
                            })
                        },
                    ) {
                        MochiProgressBar(progress = progress, modifier = Modifier.fillMaxWidth(), height = 6.dp)
                        Text("交卷后的只读回顾，不能修改答案。", style = styles.footnote, color = colors.onSurfaceVariant)
                        Text(q.stem, style = styles.titleMedium, color = colors.onSurface)
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            q.options.forEachIndexed { i, text ->
                                val isAnswer = q.answers.contains(i)
                                val isChosen = counted && chosen.contains(i)
                                OptionCard(
                                    letter = ('A'.code + i).toChar().toString(),
                                    text = text,
                                    selected = false,
                                    correct = isAnswer,
                                    wrong = isChosen && !isAnswer,
                                    dim = counted && !isAnswer && !isChosen,
                                    enabled = false,
                                    onClick = {},
                                )
                            }
                        }
                        FeedbackCard(
                            status = when { !counted -> "未作答"; correct -> "回答正确"; else -> "回答错误" },
                            accent = when { !counted -> colors.onSurfaceVariant; correct -> palette.green; else -> colors.error },
                            detail = "正确答案：${Text.letters(q.answers)}\n你的答案：${if (counted) Text.letters(chosen) else "未作答"}",
                        )
                        Spacer(Modifier.height(76.dp))
                    }
                    MochiSurface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        shape = MochiTheme.shapes.extraLarge,
                        color = colors.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MochiButton(
                                onClick = { Store.reviewIndex-- },
                                enabled = idx > 0,
                                style = MochiButtonStyle.Glass,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.weight(1f),
                            ) { Text("上一题") }
                            MochiButton(
                                onClick = { Store.reviewIndex++ },
                                enabled = idx < list.lastIndex,
                                style = MochiButtonStyle.ProminentGlass,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.weight(1f),
                            ) { Text("下一题") }
                        }
                    }
                }
            },
            panel = {
                QuestionPanelPane(
                    questions = list,
                    cells = cells,
                    legend = legend,
                    currentIndex = idx,
                    visible = dockShown,
                    onJump = { Store.reviewIndex = it },
                    onClose = { Store.setDockPanelShown(false) },
                    modifier = Modifier.width(panelWidth),
                )
            },
        )
        // 底部题目面板始终保留在组合中（宽屏时仅隐藏），避免窗口跨断点缩放时直接卸载正在动画的 MochiSheet
        QuestionPanelSheet(
            questions = list,
            cells = cells,
            legend = legend,
            currentIndex = idx,
            onJump = { Store.reviewIndex = it },
        )
    }
}
