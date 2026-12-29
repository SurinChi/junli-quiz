package com.dsh.junli.webexp

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSliderRow
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
fun KnowledgeListScreen() {
    val saves = sortNamedSaves(Store.state.knowledgeSaves, { it.pinned }, { it.updatedAt })
    RootScaffold("速记") {
        ButtonPrimary("新速记") { Store.startNewKnowledgeSave() }
        if (saves.isEmpty()) {
            MochiEmptyState(title = "还没有速记存档", message = "点击上方按钮开始记忆知识点。")
        } else {
            MochiListSection(header = "存档") {
                saves.forEach { save -> SwipeSaveRow("knowledge", save) { navigate("#/knowledge/run/${save.id}") } }
            }
        }
    }
}

@Composable
fun KnowledgeRunScreen(id: String) {
    val save = Store.findKnowledgeSave(id)
    if (save == null) {
        LaunchedEffect(id) { navigate("#/knowledge") }
        return
    }
    val colors = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    if (save.currentId == null) {
        val next = Store.nextKnowledgeId(save, false)
        if (next != null) { save.currentId = next; Store.commit() }
    }
    val mastered = Store.knowledgeMastered(save)
    val total = Bank.knowledge.size
    val point = save.currentId?.let { Bank.kById[it] }
    DetailScaffold("知识点速记", "已记 $mastered / $total 条", "#/knowledge") {
        MochiProgressBar(progress = if (total == 0) 0f else mastered.toFloat() / total, modifier = Modifier.fillMaxWidth(), height = 8.dp)
        if (point == null) {
            MochiEmptyState(title = "全部记住了", message = "已记 $total 条。", action = { ButtonGlass("返回列表") { navigate("#/knowledge") } })
        } else {
            Text("${point.chapter} · 第 ${point.index} 条", style = styles.footnote, color = colors.primary, modifier = Modifier.padding(horizontal = 4.dp))
            MochiListSection {
                Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                    Text(point.content, style = styles.body.copy(lineHeight = 28.sp), color = colors.onSurface)
                }
            }
            ButtonPrimary("已记住") { Store.markKnowledgeMastered() }
            ButtonGlass("跳过") { Store.skipKnowledge() }
        }
    }
}

@Composable
fun TermListScreen() {
    val saves = sortNamedSaves(Store.state.termSaves, { it.pinned }, { it.updatedAt })
    RootScaffold("名词") {
        ButtonPrimary("新名词") { Store.startNewTermSave() }
        if (saves.isEmpty()) {
            MochiEmptyState(title = "还没有名词存档", message = "点击上方按钮开始看名词解释。")
        } else {
            MochiListSection(header = "存档") {
                saves.forEach { save -> SwipeSaveRow("term", save) { navigate("#/terms/run/${save.id}") } }
            }
        }
    }
}

@Composable
fun TermRunScreen(id: String) {
    val save = Store.findTermSave(id)
    if (save == null) {
        LaunchedEffect(id) { navigate("#/terms") }
        return
    }
    val colors = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    if (save.currentId == null && Bank.terms.isNotEmpty()) {
        val picked = Bank.terms.random()
        save.currentId = picked.id; save.seenIds = mutableListOf(picked.id); Store.commit()
    }
    val curId = save.currentId
    if (curId != null && curId !in save.seenIds) {
        save.seenIds.add(curId); Store.commit()
    }
    val total = Bank.terms.size
    val seen = Store.termSeen(save)
    val complete = Store.isTermComplete(save)
    val term = save.currentId?.let { Bank.tById[it] }
    val revealed = save.currentId != null && Store.revealedTermId == save.currentId
    DetailScaffold(
        title = "名词解释",
        subtitle = if (complete) "第 ${save.rounds + 1} 轮 · 本轮已完成" else "第 ${save.rounds + 1} 轮 · 本轮已看 $seen / $total",
        backHash = "#/terms",
    ) {
        MochiProgressBar(progress = if (total == 0) 0f else seen.toFloat() / total, modifier = Modifier.fillMaxWidth(), height = 8.dp)
        if (term == null) {
            MochiEmptyState(title = if (total == 0) "暂无名词解释" else "正在准备下一轮…")
        } else {
            MochiListSection {
                Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("名词", style = styles.footnote, color = colors.primary)
                    Text(term.term, style = styles.titleLarge, color = colors.onSurface, modifier = Modifier.padding(top = 8.dp))
                    if (!revealed) {
                        Box(Modifier.fillMaxWidth().padding(top = 18.dp)) { ButtonPrimary("显示解释") { Store.revealedTermId = save.currentId } }
                    } else {
                        Text("解释", style = styles.footnote, color = colors.primary, modifier = Modifier.padding(top = 20.dp))
                        Text(term.definition, style = styles.body.copy(lineHeight = 28.sp), color = colors.onSurface, modifier = Modifier.padding(top = 8.dp))
                        if (complete) {
                            Text("本轮已看完", style = styles.subhead, color = colors.primary, modifier = Modifier.padding(top = 20.dp))
                            Box(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                                ButtonPrimary("开始新一轮") { Store.revealedTermId = null; Store.startNewTermRound(save) }
                            }
                        } else {
                            Box(Modifier.fillMaxWidth().padding(top = 20.dp)) {
                                ButtonPrimary("下一个") { Store.revealedTermId = null; Store.nextTerm(save) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val AGREEMENT_SECTIONS = listOf(
    "一、服务内容" to "“军理刷题”网页版是一款在浏览器本地运行的军事理论学习工具，提供单项选择题练习、知识点速记、名词解释和本地学习记录。题库与学习资料仅供学习参考，不代表官方答案。",
    "二、使用方式" to "本站无需注册账号，也不提供在线账号服务。请按自己的学习需要合理使用；请勿将本站用于考试作弊或其他违反法律法规和考场规则的用途。",
    "三、本地数据" to "答题记录、存档和设置只保存在当前浏览器的本地存储（localStorage）中。你可以通过设置页或浏览器清除站点数据来删除它们；清除浏览器数据、更换浏览器或更换设备后不会同步。",
    "四、联网与数据" to "只有以下操作会联网：题库静默更新会在启动时从 Gitee 读取题库版本并下载题库文件；反馈和题库勘误/新增会在你点击发送时通过 FormSubmit 发到作者邮箱。本站不会上传你的学习记录。",
    "五、内容与责任" to "我们尽力校对题库和知识点，但不保证全部内容完全无误。请自行判断并合理使用；因依赖本站内容或使用本站产生的后果，由使用者自行承担。",
    "六、协议变更" to "本协议可能随版本更新而调整。协议更新后继续使用本站，即表示你接受更新后的内容；如不同意，请停止使用。",
)

@Composable
fun OnboardingScreen() {
    val colors = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
        if (Store.oobeStep == 0) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 28.dp)) {
                Text("欢迎使用军理刷题", style = styles.largeTitle, color = colors.onSurface)
                Text("开始前，请先阅读并同意《用户协议》。", style = styles.subhead, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(20.dp))
                AGREEMENT_SECTIONS.forEachIndexed { index, (heading, body) ->
                    Text(heading, style = styles.titleMedium, color = colors.onSurface)
                    Text(body, style = styles.body.copy(lineHeight = 25.sp), color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    if (index < AGREEMENT_SECTIONS.lastIndex) Spacer(Modifier.height(16.dp))
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.Center) {
                Text("准备好开始了吗？", style = styles.largeTitle, color = colors.onSurface)
                Text(
                    "${Bank.questions.size} 道单选题、${Bank.knowledge.size} 条知识点和 ${Bank.terms.size} 个名词解释，随时刷题、随时复习。\n\n所有学习记录只保存在你的浏览器里。",
                    style = styles.subhead, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp),
                )
                Text("点击右下角按钮，即表示你已阅读并同意《用户协议》。", style = styles.footnote, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 28.dp))
            }
        }
        MochiIconButton(
            onClick = {
                if (Store.oobeStep == 0) Store.oobeStep = 1
                else {
                    Store.state = Store.state.copy(onboarded = true)
                    Store.commit()
                    localStorageSet(ANNOUNCEMENT_SEEN_KEY, APP_VERSION)
                    Store.announcementVisible = false
                    navigate("#/practice")
                }
            },
            style = MochiButtonStyle.ProminentGlass,
            size = 56.dp,
            cornerRadius = 28.dp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
        ) { AppIcon("arrow-right", tint = colors.onPrimary, size = 24.dp) }
    }
}

/** 搜索结果里的长文本摘要：超出长度时截断并加省略号。 */
private fun searchSnippet(text: String, maxLength: Int = 42): String =
    if (text.length <= maxLength) text else text.take(maxLength) + "…"

@Composable
fun SearchScreen() {
    var query by remember { mutableStateOf("") }
    // 与旧版一致：每次进入搜索页都回到「全部」分类
    LaunchedEffect(Unit) { Store.searchFilter = "all" }
    val trimmed = query.trim().lowercase()
    // 题目：题干、选项（含正确答案选项文本）任意命中即列出
    val qMatches = if (trimmed.isEmpty()) emptyList() else Bank.questions.filter {
        it.stem.contains(trimmed, ignoreCase = true) ||
            it.options.any { o -> o.contains(trimmed, ignoreCase = true) } ||
            it.answers.any { a -> it.options.getOrNull(a)?.contains(trimmed, ignoreCase = true) == true }
    }
    // 知识点与名词解释：内容/术语/释义命中关键词也列出
    val knowItemMatches = if (trimmed.isEmpty()) emptyList() else Bank.knowledge.filter {
        it.content.contains(trimmed, ignoreCase = true) || it.chapter.contains(trimmed, ignoreCase = true)
    }
    val termItemMatches = if (trimmed.isEmpty()) emptyList() else Bank.terms.filter {
        it.term.contains(trimmed, ignoreCase = true) || it.definition.contains(trimmed, ignoreCase = true)
    }
    val quizMatches = if (trimmed.isEmpty()) emptyList() else sortSaves(Store.state.quizSaves).filter {
        Text.displayName(it.name, it.createdAt).contains(trimmed, ignoreCase = true) || Text.modeTitle(it.mode).contains(trimmed, ignoreCase = true)
    }
    val knowMatches = if (trimmed.isEmpty()) emptyList() else sortNamedSaves(Store.state.knowledgeSaves, { it.pinned }, { it.updatedAt }).filter {
        Text.displayName(it.name, it.createdAt).contains(trimmed, ignoreCase = true) || "知识点速记 速记".contains(trimmed, ignoreCase = true)
    }
    val termMatches = if (trimmed.isEmpty()) emptyList() else sortNamedSaves(Store.state.termSaves, { it.pinned }, { it.updatedAt }).filter {
        Text.displayName(it.name, it.createdAt).contains(trimmed, ignoreCase = true) || "名词解释 名词".contains(trimmed, ignoreCase = true)
    }
    val total = qMatches.size + quizMatches.size + knowItemMatches.size + knowMatches.size + termItemMatches.size + termMatches.size
    val filters = listOf("all", "questions", "quiz", "knowledge", "terms")
    val counts = mapOf(
        "all" to total, "questions" to qMatches.size, "quiz" to quizMatches.size,
        "knowledge" to knowItemMatches.size + knowMatches.size,
        "terms" to termItemMatches.size + termMatches.size,
    )
    val filterLabels = mapOf("all" to "全部", "questions" to "题目", "quiz" to "刷题", "knowledge" to "知识点", "terms" to "名词")
    // 结果可能很多（题库 1000+ 题）：改用懒加载骨架只创建屏幕附近的行，
    // 并且不再截断——每个分类都展示全部匹配结果。
    MochiLazyCompactTitleScaffold(
        title = "搜索",
        navigationIcon = { MochiBackButton(onClick = { navigate(Store.returnHash) }) },
    ) {
        item(key = "search-field") {
            MochiTextField(
                value = query,
                onValueChange = { query = it.take(40) },
                placeholder = "搜索题目、答案、存档、知识点、名词",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                clearButton = true,
            )
        }
        if (trimmed.isEmpty()) {
            item(key = "search-empty") {
                MochiEmptyState(title = "输入关键词搜索", message = "可以搜索题目、答案、存档、知识点和名词。")
            }
        } else if (total == 0) {
            item(key = "search-none") {
                MochiEmptyState(title = "没有找到相关内容", message = "换个关键词试试。")
            }
        } else {
            item(key = "search-chips") {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    filters.forEach { key ->
                        MochiChip(label = "${filterLabels[key]} ${counts[key] ?: 0}", selected = Store.searchFilter == key, showCheck = true, onClick = { Store.searchFilter = key })
                    }
                }
            }
            if (Store.searchFilter == "all" || Store.searchFilter == "questions") {
                if (qMatches.isNotEmpty()) {
                    mochiListSection("search-questions", header = "题目 · ${qMatches.size}") {
                        rows(qMatches, key = { it.id }) { item ->
                            MochiListRow(title = item.stem, value = "答案 ${Text.letters(item.answers)}", chevron = true, onClick = {
                                Store.showInfo(
                                    "题目",
                                    buildString {
                                        append(item.stem); append("\n\n")
                                        item.options.forEachIndexed { i, o -> append(('A'.code + i).toChar()); append(". "); append(o); append('\n') }
                                        append("\n正确答案："); append(Text.letters(item.answers))
                                    },
                                    "关闭",
                                )
                            })
                        }
                    }
                }
            }
            if (Store.searchFilter == "all" || Store.searchFilter == "quiz") {
                if (quizMatches.isNotEmpty()) {
                    mochiListSection("search-quiz", header = "刷题存档 · ${quizMatches.size}") {
                        rows(quizMatches, key = { it.id }) { s ->
                            MochiListRow(title = Text.displayName(s.name, s.createdAt), value = Text.modeTitle(s.mode), chevron = true, onClick = { Store.openQuizSave(s.id) })
                        }
                    }
                }
            }
            if (Store.searchFilter == "all" || Store.searchFilter == "knowledge") {
                if (knowItemMatches.isNotEmpty()) {
                    mochiListSection("search-knowledge-items", header = "知识点 · ${knowItemMatches.size}") {
                        rows(knowItemMatches, key = { "k${it.id}" }) { k ->
                            MochiListRow(
                                title = searchSnippet(k.content),
                                subtitle = "${k.chapter} · 第 ${k.index} 条",
                                chevron = true,
                                onClick = {
                                    Store.showInfo("知识点", "${k.chapter} · 第 ${k.index} 条\n\n${k.content}", "关闭")
                                },
                            )
                        }
                    }
                }
                if (knowMatches.isNotEmpty()) {
                    mochiListSection("search-knowledge", header = "知识点存档 · ${knowMatches.size}") {
                        rows(knowMatches, key = { it.id }) { s ->
                            MochiListRow(title = Text.displayName(s.name, s.createdAt), value = "${Store.knowledgeMastered(s)}/${Bank.knowledge.size}", chevron = true, onClick = { navigate("#/knowledge/run/${s.id}") })
                        }
                    }
                }
            }
            if (Store.searchFilter == "all" || Store.searchFilter == "terms") {
                if (termItemMatches.isNotEmpty()) {
                    mochiListSection("search-term-items", header = "名词解释 · ${termItemMatches.size}") {
                        rows(termItemMatches, key = { "t${it.id}" }) { t ->
                            MochiListRow(
                                title = t.term,
                                subtitle = searchSnippet(t.definition),
                                chevron = true,
                                onClick = {
                                    Store.showInfo("名词", "${t.term}\n\n${t.definition}", "关闭")
                                },
                            )
                        }
                    }
                }
                if (termMatches.isNotEmpty()) {
                    mochiListSection("search-terms", header = "名词存档 · ${termMatches.size}") {
                        rows(termMatches, key = { it.id }) { s ->
                            MochiListRow(title = Text.displayName(s.name, s.createdAt), value = "${Store.termSeen(s)}/${Bank.terms.size}", chevron = true, onClick = { navigate("#/terms/run/${s.id}") })
                        }
                    }
                }
            }
            val anyShown = when (Store.searchFilter) {
                "questions" -> qMatches.isNotEmpty()
                "quiz" -> quizMatches.isNotEmpty()
                "knowledge" -> knowItemMatches.isNotEmpty() || knowMatches.isNotEmpty()
                "terms" -> termItemMatches.isNotEmpty() || termMatches.isNotEmpty()
                else -> true
            }
            if (!anyShown) {
                item(key = "search-cat-empty") {
                    MochiEmptyState(title = "这个分类下没有结果", message = "切换其他分类试试。")
                }
            }
        }
    }
}

@Composable
fun SettingsScreen() {
    val scope = rememberCoroutineScope()
    val s = Store.state.settings
    val recorded = Store.state.questionRecords.size
    val wrongTotal = Store.state.questionRecords.values.sumOf { it.wrongs }
    DetailScaffold("设置", backHash = Store.returnHash) {
        MochiListSection(header = "答题设置") {
            MochiListRow(title = "答对后自动下一题", trailing = { MochiSwitch(checked = s.autoAdvanceEnabled, onCheckedChange = { s.autoAdvanceEnabled = it; Store.commit() }) })
            if (s.autoAdvanceEnabled) {
                MochiListSliderRow(
                    value = s.autoAdvanceSeconds.toFloat(),
                    onValueChange = { s.autoAdvanceSeconds = Text.round1(it.toDouble()); Store.commit(false) },
                    onValueChangeFinished = { Store.commit() },
                    valueRange = 0f..10f,
                    steps = 0,
                    title = "停留时间",
                    valueText = "${Text.oneDecimal(s.autoAdvanceSeconds)} 秒",
                )
                MochiListRow(title = "精确输入", value = "0–10 秒", chevron = true, onClick = {
                    Store.showInput(
                        initial = Text.oneDecimal(s.autoAdvanceSeconds), placeholder = "0.7", maxLength = 4,
                        title = "精确输入停留时间", message = "请输入 0 到 10 秒，最多一位小数。", okLabel = "确定",
                        validate = { Regex("^\\d+(\\.\\d)?$").matches(it.trim()) && (it.trim().toDoubleOrNull() ?: -1.0) in 0.0..10.0 },
                        error = "请输入 0 到 10 之间的数字（最多一位小数）。",
                    ) { v -> s.autoAdvanceSeconds = Text.round1(v.trim().toDouble()); Store.commit() }
                })
            }
            MochiListRow(
                title = "取消二次确认",
                subtitle = "开启后选中答案即提交",
                trailing = { MochiSwitch(checked = s.instantSubmit, onCheckedChange = { s.instantSubmit = it; Store.commit() }) },
            )
        }
        MochiListSection(header = "启动", footer = "开启后，下次从根地址打开会自动进入旧版；可在任意版本随时关闭。") {
            MochiListRow(
                title = "默认进入旧版",
                trailing = {
                    MochiSwitch(checked = Store.defaultLegacy, onCheckedChange = {
                        Store.setDefaultLegacy(it)
                        Store.toast(if (it) "下次打开将默认进入旧版" else "下次打开将默认进入新版")
                    })
                },
            )
        }
        MochiListSection(header = "存档卡片") {
            MochiListRow(title = "正确率", trailing = { MochiSwitch(s.saveCardShowAccuracy, { s.saveCardShowAccuracy = it; Store.commit() }) })
            MochiListRow(title = "用时", trailing = { MochiSwitch(s.saveCardShowTime, { s.saveCardShowTime = it; Store.commit() }) })
            MochiListRow(title = "状态", trailing = { MochiSwitch(s.saveCardShowStatus, { s.saveCardShowStatus = it; Store.commit() }) })
            MochiListRow(title = "进度条", trailing = { MochiSwitch(s.saveCardShowProgress, { s.saveCardShowProgress = it; Store.commit() }) })
        }
        MochiListSection(header = "答题记录", footer = "已记录 $recorded 题 · 做错 $wrongTotal 次") {
            MochiListRow(title = "清除答题记录", destructive = true, onClick = { Store.clearRecords() })
        }
        MochiListSection(header = "存档", footer = "删除后无法恢复。") {
            MochiListRow(title = "删除全部刷题存档", value = "${Store.state.quizSaves.size} 个", destructive = true, enabled = Store.state.quizSaves.isNotEmpty(), onClick = { Store.clearSaves("quiz") })
            MochiListRow(title = "删除全部知识点存档", value = "${Store.state.knowledgeSaves.size} 个", destructive = true, enabled = Store.state.knowledgeSaves.isNotEmpty(), onClick = { Store.clearSaves("knowledge") })
            MochiListRow(title = "删除全部名词解释存档", value = "${Store.state.termSaves.size} 个", destructive = true, enabled = Store.state.termSaves.isNotEmpty(), onClick = { Store.clearSaves("term") })
        }
        MochiListSection(header = "数据迁移", footer = "可在 Android 与网页版之间互通。覆盖会替换本机全部数据；融合会合并记录与存档。") {
            MochiListRow(title = "导出数据", value = "JSON 备份", chevron = true, onClick = { Store.exportBackup(scope) })
            MochiListRow(title = "导入数据", value = "覆盖 / 融合", chevron = true, onClick = { Store.requestImport(scope) })
        }
        MochiListSection(header = "题库", footer = "静默更新会在启动时后台检查 Gitee，下载完成后在下次打开替换题库并弹出公告；原有答题记录和存档会保留。") {
            MochiListRow(title = "题库版本", value = currentBankVersion())
            MochiListRow(title = "题库题目数量", value = "${Bank.questions.size} 题")
            pendingBankVersion()?.let { pending ->
                MochiListRow(title = "待生效题库", value = "v$pending（下次打开）")
            }
            MochiListRow(
                title = "题库静默更新",
                trailing = {
                    MochiSwitch(checked = s.bankUpdateMode != "never", onCheckedChange = {
                        s.bankUpdateMode = if (it) "silent" else "never"
                        Store.commit()
                        if (it) scope.launch { runCatching { checkBankUpdate(Bank, force = true) }.onSuccess { v -> if (v != null) Store.commit(false) } }
                    })
                },
            )
        }
    }
}

@Composable
fun LicensesScreen() {
    // 新版网页基于 Kotlin/Wasm + Compose Multiplatform + Mochi Compose，开源许可按实际使用的组件更新
    val entries = listOf(
        Triple("Mochi Compose（界面组件）", "Apache License 2.0", "https://github.com/feice11/mochi-compose"),
        Triple("Compose Multiplatform", "界面框架 · Apache License 2.0", "https://github.com/JetBrains/compose-multiplatform"),
        Triple("Kotlin / kotlinx 基础库", "Apache License 2.0", "https://kotlinlang.org/"),
        Triple("Kyant Backdrop / Capsule", "玻璃与形状 · Apache License 2.0", "https://github.com/Kyant0/AndroidLiquidGlass"),
        Triple("Skiko（图形绑定）", "Apache License 2.0", "https://github.com/JetBrains/skiko"),
        Triple("Skia（2D 图形引擎）", "BSD-3-Clause", "https://skia.org/"),
        Triple("Lucide Icons（图标）", "ISC License", "https://lucide.dev/license"),
        Triple("Noto Sans（字体）", "SIL Open Font License 1.1", "https://fonts.google.com/noto/specimen/Noto+Sans"),
    )
    val colors = MochiTheme.colorScheme
    DetailScaffold("开源软件许可", "本站使用的开源组件", Store.returnHash) {
        MochiListSection(
            header = "第三方组件",
            footer = "点击条目可打开项目页查看完整许可文本；以上开源组件分别采用 Apache License 2.0、BSD-3-Clause、ISC License 与 SIL Open Font License 1.1。",
        ) {
            entries.forEach { (name, lic, url) ->
                MochiListRow(title = name, subtitle = lic, chevron = true, onClick = { openExternal(url) })
            }
        }
        MochiListSection(header = "题库与内容") {
            MochiListRow(title = "题库与学习资料", value = "原 Android 版整理", chevron = true, onClick = { openExternal(SITE_URL) })
        }
        Text(
            "Apache License 2.0: https://www.apache.org/licenses/LICENSE-2.0",
            style = MochiTheme.textStyles.footnote,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Text(
            "新版网页使用 Kotlin/Wasm 构建，界面组件基于 Mochi Compose；旧版纯静态网页（HTML / CSS / JavaScript）完整保留在 legacy/ 目录。",
            style = MochiTheme.textStyles.footnote,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun AgreementScreen() {
    val colors = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    DetailScaffold("用户协议", null, Store.returnHash) {
        MochiListSection {
            Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                AGREEMENT_SECTIONS.forEachIndexed { index, (heading, body) ->
                    Text(heading, style = styles.titleMedium, color = colors.onSurface)
                    Text(body, style = styles.body.copy(lineHeight = 26.sp), color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    if (index < AGREEMENT_SECTIONS.lastIndex) Spacer(Modifier.height(18.dp))
                }
            }
        }
    }
}

@Composable
fun FeedbackScreen() {
    val scope = rememberCoroutineScope()
    var content by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    DetailScaffold("反馈", backHash = Store.returnHash) {
        MochiListSection(header = "反馈内容") {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MochiTextField(value = content, onValueChange = { content = it.take(2000) }, placeholder = "遇到的问题或建议", singleLine = false, maxLines = 8)
                    Text("${content.length} / 2000", style = MochiTheme.textStyles.footnote.copy(textAlign = TextAlign.End), color = MochiTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
                }
                MochiTextField(value = contact, onValueChange = { contact = it.take(80) }, placeholder = "联系方式（可选）", singleLine = true)
            }
        }
        ButtonPrimary(label = if (Store.busy) "发送中…" else "发送反馈", enabled = content.isNotBlank() && !Store.busy) {
            Store.sendForm(scope, "feedback", content, contact)
        }
        Text("会附带应用版本、题库版本和浏览器信息。", style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
fun BankUpdateScreen() {
    val scope = rememberCoroutineScope()
    var content by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    // 与旧版一致：每次进入题库更新页都清空上次挑选的附件
    LaunchedEffect(Unit) { Store.bankFiles = emptyList() }
    val files = Store.bankFiles
    val knownTotal = files.sumOf { it.size }
    val tooLarge = knownTotal > MAX_ATTACHMENT_BYTES
    DetailScaffold("题库勘误/新增", backHash = Store.returnHash) {
        MochiListSection(header = "勘误/新增说明") {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MochiTextField(value = content, onValueChange = { content = it.take(4000) }, placeholder = "补充或修正的题目、选项、答案或知识点", singleLine = false, maxLines = 8)
                    Text("${content.length} / 4000", style = MochiTheme.textStyles.footnote.copy(textAlign = TextAlign.End), color = MochiTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
                }
                MochiTextField(value = contact, onValueChange = { contact = it.take(80) }, placeholder = "联系方式（可选）", singleLine = true)
            }
        }
        MochiListSection(header = "附件") {
            files.forEachIndexed { i, f ->
                MochiListRow(title = f.name, value = Text.size(f.size), enabled = !Store.busy, trailing = {
                    MochiIconButton(onClick = { Store.bankFiles = files.filterIndexed { idx, _ -> idx != i } }, style = MochiButtonStyle.Text, size = 34.dp) {
                        AppIcon("x", tint = MochiTheme.colorScheme.error, size = 19.dp)
                    }
                })
            }
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                ButtonGlass(label = "添加附件", enabled = !Store.busy && files.size < MAX_ATTACHMENTS) {
                    scope.launch {
                        val picked = pickAttachments()
                        if (picked.isNotEmpty()) {
                            val next = Store.bankFiles.toMutableList()
                            for (f in picked) {
                                if (next.size >= MAX_ATTACHMENTS) { Store.toast("最多添加 $MAX_ATTACHMENTS 个附件"); break }
                                if (next.any { it.name == f.name && it.size == f.size && it.lastModified == f.lastModified }) continue
                                next.add(f)
                            }
                            Store.bankFiles = next
                        }
                    }
                }
            }
        }
        val note = when {
            tooLarge -> "附件总计超过 10MB，请移除或压缩后再试。"
            else -> "最多 $MAX_ATTACHMENTS 个，总计不超过 10MB。"
        }
        Text(note, style = MochiTheme.textStyles.footnote, color = if (tooLarge) MochiTheme.colorScheme.error else MochiTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        ButtonPrimary(
            label = if (Store.busy) "发送中…" else "发送勘误/新增",
            enabled = (content.isNotBlank() || files.isNotEmpty()) && !Store.busy && !tooLarge,
        ) { Store.sendForm(scope, "bank", content, contact, Store.bankFiles) }
        Text("会附带应用版本、题库版本和浏览器信息。", style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
    }
}
