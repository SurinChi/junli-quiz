package com.dsh.junli.webexp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import ui.feice.mochi.basic.MochiDialogActionRole
import kotlin.math.max
import kotlin.math.roundToInt

private const val DOCK_PANEL_PREF_KEY = "junli_web_dock_panel"

data class DialogAction(
    val label: String,
    val role: MochiDialogActionRole = MochiDialogActionRole.Default,
    val enabled: Boolean = true,
    val onClick: () -> Unit = {},
)

data class DialogSpec(
    val title: String,
    val message: String? = null,
    val actions: List<DialogAction>,
    val inputInitial: String? = null,
    val inputPlaceholder: String? = null,
    val inputMaxLength: Int = 24,
    val inputValidate: (String) -> Boolean = { true },
    val inputError: String = "输入无效",
    val extraNote: String? = null,
    val extraNote2: String? = null,
)

object Store {
    // 业务字段就地可变，commit() 通过 state.copy() 通知重组；
    // 必须用 neverEqualPolicy，否则 data class 的无参 copy() 结构相等，Compose 会跳过重组。
    var state by mutableStateOf(loadAppState(), policy = neverEqualPolicy())
    var route by mutableStateOf(Route("practice"))
    var drawerOpen by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null)
    var dialog by mutableStateOf<DialogSpec?>(null)
    var sheetVisible by mutableStateOf(false)
    // 宽屏题目面板是否停靠展示（独立于备份数据的界面偏好，按浏览器记住上次选择）
    var dockPanelShown by mutableStateOf(localStorageGet(DOCK_PANEL_PREF_KEY) != "0")
    // 是否默认启动旧版（浏览器本地偏好，两个版本共用同一个 localStorage 键）
    var defaultLegacy by mutableStateOf(localStorageGet(DEFAULT_VERSION_KEY) == "legacy")
    // 重要更新公告是否显示（每个版本关闭一次后不再弹出）
    var announcementVisible by mutableStateOf(false)
    // 题库云更新公告（重要更新公告优先，关闭后再展示）
    var bankNoticeVisible by mutableStateOf(false)
    var bankNoticeVersion by mutableStateOf("")
    var bankNoticeNotes by mutableStateOf("")
    var oobeStep by mutableStateOf(0)
    var returnHash by mutableStateOf("#/practice")
    var searchFilter by mutableStateOf("all")
    var reviewIndex by mutableStateOf(0)
    var revealedTermId by mutableStateOf<Int?>(null)
    var bankFiles by mutableStateOf<List<PickedFile>>(emptyList())
    var autoUntil by mutableStateOf(0L)
    var examRemain by mutableStateOf(0L)
    var busy by mutableStateOf(false)
    var androidDownloadBusy by mutableStateOf(false)
    var autoRemain by mutableStateOf(0L)
    var pendingImport by mutableStateOf<AppState?>(null)
    var importError by mutableStateOf<String?>(null)
    var inputErrorVisible by mutableStateOf(false)
    private var suppressNextDismiss = false

    private var toastUntil = 0L
    private var lastTimingSave: Pair<String, String>? = null
    private var lastTimingAt = 0L
    private var unsavedTime = 0L

    fun commit(persist: Boolean = true) {
        if (persist) saveAppState(state)
        state = state.copy()
    }

    fun setDockPanelShown(shown: Boolean) {
        dockPanelShown = shown
        localStorageSet(DOCK_PANEL_PREF_KEY, if (shown) "1" else "0")
    }

    fun setDefaultLegacy(enabled: Boolean) {
        defaultLegacy = enabled
        localStorageSet(DEFAULT_VERSION_KEY, if (enabled) "legacy" else "new")
    }

    fun markAnnouncementSeen() {
        localStorageSet(ANNOUNCEMENT_SEEN_KEY, APP_VERSION)
        announcementVisible = false
    }

    fun prepareBankNotice() {
        val notice = consumeBankNotice() ?: return
        bankNoticeVersion = notice.version
        bankNoticeNotes = notice.notes
        bankNoticeVisible = true
    }

    fun dismissBankNotice() {
        bankNoticeVisible = false
    }

    fun toast(message: String, ms: Long = 1800L) {
        toast = message
        toastUntil = currentTimeMillis() + ms
    }

    fun tick() {
        val now = currentTimeMillis()
        if (toast != null && now >= toastUntil) toast = null
        val r = route
        if (r.name == "quiz" && r.params.isNotEmpty()) {
            val save = findQuizSave(r.params[0])
            if (save != null && !save.completed) {
                if (save.mode == Text.MODE_EXAM) {
                    examRemain = max(0L, (save.deadlineEpochMs ?: 0L) - now)
                    if (examRemain <= 0L) { submitExamSave(save, true); return }
                }
                if (autoUntil > 0L) {
                    val rem = autoUntil - now
                    if (rem <= 0L) {
                        autoUntil = 0L
                        autoRemain = 0L
                        advanceAfterAuto(save)
                    } else {
                        autoRemain = rem
                    }
                } else {
                    autoRemain = 0L
                }
            }
        }
        val active = activeTiming()
        if (active != null) {
            val delta = (now - lastTimingAt).coerceIn(0L, 60000L)
            lastTimingAt = now
            when (val target = active.second) {
                is QuizSave -> target.timeSpentMs += delta
                is KnowledgeSave -> target.timeSpentMs += delta
                is TermSave -> target.timeSpentMs += delta
            }
            unsavedTime += delta
            if (unsavedTime >= 5000L) { unsavedTime = 0L; commit() }
        }
    }

    private fun activeTiming(): Pair<String, Any>? {
        val r = route
        return when (r.name) {
            "quiz" -> r.params.firstOrNull()?.let { findQuizSave(it) }?.let { "quiz" to it }
            "knowledgeRun" -> r.params.firstOrNull()?.let { findKnowledgeSave(it) }?.let { "knowledge" to it }
            "termRun" -> r.params.firstOrNull()?.let { findTermSave(it) }?.let { "term" to it }
            else -> null
        }
    }

    fun syncTiming() {
        val active = activeTiming()
        val key = active?.let { it.first to idOf(it.second) }
        if (key != lastTimingSave) {
            if (active != null) commit()
            lastTimingSave = key
            lastTimingAt = currentTimeMillis()
            unsavedTime = 0L
        }
    }

    private fun idOf(v: Any) = when (v) {
        is QuizSave -> v.id
        is KnowledgeSave -> v.id
        is TermSave -> v.id
        else -> ""
    }

    // ---------- 查找与统计 ----------

    fun findQuizSave(id: String) = state.quizSaves.firstOrNull { it.id == id }
    fun findKnowledgeSave(id: String) = state.knowledgeSaves.firstOrNull { it.id == id }
    fun findTermSave(id: String) = state.termSaves.firstOrNull { it.id == id }
    fun quizSaveTotal(save: QuizSave) = save.questionIds.size
    fun quizSaveAnswered(save: QuizSave) = if (save.mode == Text.MODE_EXAM) {
        save.answers.values.count { it.isNotEmpty() }
    } else {
        save.submittedIds.count { it in Bank.qById }
    }
    fun quizSaveCorrect(save: QuizSave): Int {
        var count = 0
        for (qid in save.questionIds) {
            val q = Bank.qById[qid] ?: continue
            val chosen = save.answers[qid] ?: continue
            if (chosen.isEmpty()) continue
            val counted = save.mode == Text.MODE_EXAM || qid in save.submittedIds
            if (counted && Text.sameSet(chosen, q.answers)) count++
        }
        return count
    }
    fun knowledgeMastered(save: KnowledgeSave) = save.masteredIds.count { it in Bank.kById }
    fun termSeen(save: TermSave) = save.seenIds.count { it in Bank.tById }
    fun isKnowledgeComplete(save: KnowledgeSave) = save.currentId == null || knowledgeMastered(save) >= Bank.knowledge.size
    fun isTermComplete(save: TermSave) = Bank.terms.isNotEmpty() && termSeen(save) >= Bank.terms.size
    fun wrongCount() = state.questionRecords.values.count { it.wrongs > 0 }

    fun saveMeta(kind: String, save: Any): String {
        val st = state.settings
        val parts = mutableListOf<String>()
        when (kind) {
            "quiz" -> {
                save as QuizSave
                val total = save.questionIds.size
                val answered = quizSaveAnswered(save)
                val showAcc = st.saveCardShowAccuracy && total > 0 && (save.completed || (save.mode != Text.MODE_EXAM && answered > 0))
                if (showAcc) parts.add("${if (answered > 0) (quizSaveCorrect(save) * 100.0 / answered).roundToInt() else 0}%")
                if (st.saveCardShowTime) parts.add(Text.duration(save.timeSpentMs))
                if (st.saveCardShowStatus) parts.add(if (save.completed) "已完成" else "进行中")
            }
            "knowledge" -> {
                save as KnowledgeSave
                if (st.saveCardShowTime) parts.add(Text.duration(save.timeSpentMs))
                if (st.saveCardShowStatus) parts.add(if (isKnowledgeComplete(save)) "已完成" else "进行中")
            }
            "term" -> {
                save as TermSave
                if (st.saveCardShowTime) parts.add(Text.duration(save.timeSpentMs))
                if (st.saveCardShowStatus) parts.add(if (isTermComplete(save)) "本轮已完成" else "第 ${save.rounds + 1} 轮")
            }
        }
        return parts.joinToString(" · ")
    }

    fun saveFraction(kind: String, save: Any): Float {
        val denominator = when (kind) {
            "quiz" -> (save as QuizSave).questionIds.size
            "knowledge" -> Bank.knowledge.size
            else -> Bank.terms.size
        }
        if (denominator == 0) return 0f
        val numerator = when (kind) {
            "quiz" -> quizSaveAnswered(save as QuizSave)
            "knowledge" -> knowledgeMastered(save as KnowledgeSave)
            else -> termSeen(save as TermSave)
        }
        return (numerator.toFloat() / denominator).coerceIn(0f, 1f)
    }

    fun parentHash(r: Route): String? = when (r.name) {
        "practice", "knowledge", "terms" -> null
        "mode", "quiz", "result" -> "#/mode/${findQuizSave(r.params.firstOrNull() ?: "")?.mode ?: Text.MODE_SEQUENTIAL}"
        "review" -> "#/result/${r.params.firstOrNull() ?: ""}"
        "knowledgeRun" -> "#/knowledge"
        "termRun" -> "#/terms"
        else -> returnHash
    }

    // ---------- 业务动作 ----------

    fun recordAttempt(qid: Int, correct: Boolean) {
        val r = state.questionRecords[qid] ?: QuestionRecord()
        r.attempts += 1
        if (!correct) r.wrongs += 1
        r.lastCorrect = correct
        state.questionRecords[qid] = r
    }

    fun startNewQuizSave(mode: String) {
        val pool = when (mode) {
            Text.MODE_SEQUENTIAL -> Bank.questions
            Text.MODE_RANDOM -> Text.shuffle(Bank.questions).take(RANDOM_COUNT)
            Text.MODE_WRONG -> Text.shuffle(Bank.questions.filter { (state.questionRecords[it.id]?.wrongs ?: 0) > 0 }).also {
                if (it.isEmpty()) { toast("错题本是空的，先去练习吧"); return }
            }
            Text.MODE_EXAM -> Text.shuffle(Bank.questions).take(EXAM_COUNT)
            else -> return
        }
        val now = currentTimeMillis()
        val save = QuizSave(
            id = Text.uid("q"), mode = mode, createdAt = now, updatedAt = now,
            questionIds = pool.map { it.id }.toMutableList(),
            deadlineEpochMs = if (mode == Text.MODE_EXAM) now + EXAM_DURATION_MS else null,
        )
        state.quizSaves.add(save)
        commit()
        navigate("#/quiz/${save.id}")
    }

    fun openQuizSave(id: String) {
        val save = findQuizSave(id) ?: return
        if (save.completed) { navigate("#/result/$id"); return }
        if (save.mode == Text.MODE_EXAM && save.deadlineEpochMs != null && save.deadlineEpochMs!! <= currentTimeMillis()) {
            submitExamSave(save, true); return
        }
        navigate("#/quiz/$id")
    }

    fun selectOption(opt: Int) {
        val save = currentQuizSave() ?: return
        val q = currentQuizQuestion(save) ?: return
        val submitted = save.mode != Text.MODE_EXAM && save.submittedIds.contains(q.id)
        if (submitted) return
        save.answers[q.id] = mutableListOf(opt)
        save.updatedAt = currentTimeMillis()
        // 开启「取消二次确认」后，练习模式选中答案即直接提交
        if (save.mode != Text.MODE_EXAM && state.settings.instantSubmit) {
            submitCurrentAnswer()
        } else {
            commit()
        }
    }

    fun submitCurrentAnswer() {
        val save = currentQuizSave() ?: return
        val q = currentQuizQuestion(save) ?: return
        if (save.mode == Text.MODE_EXAM || save.submittedIds.contains(q.id)) return
        val chosen = save.answers[q.id] ?: return
        if (chosen.isEmpty()) return
        save.submittedIds.add(q.id)
        recordAttempt(q.id, Text.sameSet(chosen, q.answers))
        val now = currentTimeMillis()
        save.updatedAt = now
        autoUntil = if (Text.sameSet(chosen, q.answers) && state.settings.autoAdvanceEnabled) {
            now + (state.settings.autoAdvanceSeconds * 1000).toLong()
        } else 0L
        autoRemain = if (autoUntil > 0L) (autoUntil - now).coerceAtLeast(0L) else 0L
        commit()
    }

    fun previousQuestion() {
        val save = currentQuizSave() ?: return
        if (save.index > 0) {
            save.index -= 1; autoUntil = 0L; autoRemain = 0L; save.updatedAt = currentTimeMillis(); commit()
        }
    }

    fun nextQuestion() {
        val save = currentQuizSave() ?: return
        val total = save.questionIds.size
        if (save.mode == Text.MODE_EXAM) {
            if (save.index < total - 1) { save.index += 1; save.updatedAt = currentTimeMillis(); commit() }
            return
        }
        val q = currentQuizQuestion(save)
        val submitted = q != null && save.submittedIds.contains(q.id)
        if (submitted) {
            autoUntil = 0L; autoRemain = 0L
            if (save.index < total - 1) { save.index += 1; save.updatedAt = currentTimeMillis(); commit() }
            else finishPracticeSave(save)
        } else if (save.index < total - 1) {
            save.index += 1; save.updatedAt = currentTimeMillis(); commit()
        }
    }

    fun advanceAfterAuto(save: QuizSave) {
        if (save.completed) return
        if (save.index < save.questionIds.lastIndex) {
            save.index += 1; save.updatedAt = currentTimeMillis(); commit()
        } else finishPracticeSave(save)
    }

    fun finishPracticeSave(save: QuizSave) {
        if (save.completed) return
        save.completed = true; save.autoSubmitted = false; save.updatedAt = currentTimeMillis()
        autoUntil = 0L; autoRemain = 0L
        commit()
        navigate("#/result/${save.id}")
    }

    fun submitExamSave(save: QuizSave, auto: Boolean) {
        if (save.completed) return
        for ((qid, chosen) in save.answers) {
            if (chosen.isEmpty()) continue
            val q = Bank.qById[qid] ?: continue
            recordAttempt(qid, Text.sameSet(chosen, q.answers))
        }
        save.completed = true; save.autoSubmitted = auto; save.updatedAt = currentTimeMillis()
        autoUntil = 0L; autoRemain = 0L
        commit()
        navigate("#/result/${save.id}")
    }

    fun askSubmitExam() {
        val save = currentQuizSave() ?: return
        val unanswered = max(0, save.questionIds.size - quizSaveAnswered(save))
        showConfirm(
            title = "确认交卷",
            message = if (unanswered > 0) "还有 $unanswered 题未作答，交卷后不能修改。确定交卷吗？" else "交卷后不能修改，确定交卷吗？",
            okLabel = "交卷",
            destructive = false,
        ) { submitExamSave(save, false) }
    }

    fun currentQuizSave(): QuizSave? = if (route.name == "quiz") findQuizSave(route.params.firstOrNull() ?: "") else null
    fun currentQuizQuestion(save: QuizSave): Question? = Bank.qById[save.questionIds.getOrNull(save.index) ?: return null]

    fun startNewKnowledgeSave() {
        val first = Bank.knowledge.firstOrNull()
        if (first == null) { toast("暂无知识点"); return }
        val now = currentTimeMillis()
        val save = KnowledgeSave(id = Text.uid("k"), createdAt = now, updatedAt = now, currentId = first.id)
        state.knowledgeSaves.add(save)
        commit()
        navigate("#/knowledge/run/${save.id}")
    }

    fun nextKnowledgeId(save: KnowledgeSave, skipCurrent: Boolean): Int? {
        val mastered = save.masteredIds.toSet()
        val start = max(0, Bank.knowledge.indexOfFirst { it.id == save.currentId })
        for (offset in (if (skipCurrent) 1 else 0) until Bank.knowledge.size) {
            val p = Bank.knowledge[(start + offset) % Bank.knowledge.size]
            if (p.id !in mastered) return p.id
        }
        return null
    }

    fun markKnowledgeMastered() {
        val save = currentKnowledgeSave() ?: return
        val cur = save.currentId ?: return
        if (cur !in save.masteredIds) save.masteredIds.add(cur)
        save.currentId = nextKnowledgeId(save, true)
        save.updatedAt = currentTimeMillis()
        commit()
    }

    fun skipKnowledge() {
        val save = currentKnowledgeSave() ?: return
        val next = nextKnowledgeId(save, true) ?: return
        save.currentId = next; save.updatedAt = currentTimeMillis(); commit()
    }

    fun currentKnowledgeSave(): KnowledgeSave? = if (route.name == "knowledgeRun") findKnowledgeSave(route.params.firstOrNull() ?: "") else null

    fun startNewTermSave() {
        val picked = Bank.terms.randomOrNull() ?: run { toast("暂无名词解释"); return }
        val now = currentTimeMillis()
        val save = TermSave(id = Text.uid("t"), createdAt = now, updatedAt = now, seenIds = mutableListOf(picked.id), currentId = picked.id)
        state.termSaves.add(save)
        commit()
        navigate("#/terms/run/${save.id}")
    }

    fun currentTermSave(): TermSave? = if (route.name == "termRun") findTermSave(route.params.firstOrNull() ?: "") else null

    fun nextTerm(save: TermSave) {
        val unseen = Bank.terms.filter { it.id !in save.seenIds }
        val picked = unseen.randomOrNull() ?: return
        save.seenIds.add(picked.id); save.currentId = picked.id; save.updatedAt = currentTimeMillis(); commit()
    }

    fun startNewTermRound(save: TermSave) {
        val picked = Bank.terms.randomOrNull() ?: return
        save.rounds += 1; save.seenIds = mutableListOf(picked.id); save.currentId = picked.id
        save.updatedAt = currentTimeMillis(); commit()
    }

    // ---------- 弹窗辅助 ----------

    fun showConfirm(title: String, message: String, okLabel: String = "确定", destructive: Boolean = false, onOk: () -> Unit) {
        dialog = DialogSpec(
            title = title, message = message,
            actions = listOf(
                DialogAction("取消", MochiDialogActionRole.Cancel),
                DialogAction(okLabel, if (destructive) MochiDialogActionRole.Destructive else MochiDialogActionRole.Primary) {
                    dialog = null; onOk()
                },
            ),
        )
    }

    fun showInfo(title: String, message: String, actionLabel: String = "好的") {
        dialog = DialogSpec(title = title, message = message, actions = listOf(DialogAction(actionLabel, MochiDialogActionRole.Cancel) { dialog = null }))
    }

    fun downloadAndroid(scope: CoroutineScope) {
        if (androidDownloadBusy) return
        androidDownloadBusy = true
        drawerOpen = false
        toast("正在获取最新 Android 版本…")
        scope.launch {
            try {
                val rel = fetchLatestAndroidRelease()
                startAndroidDownload(rel.downloadUrl)
                toast("开始下载 ${rel.fileName}")
            } catch (e: Exception) {
                openSameTab(ANDROID_RELEASES_URL)
                toast("获取失败，已打开 Gitee 发布页")
            } finally {
                androidDownloadBusy = false
            }
        }
    }

    fun updateDialogInput(value: String) {
        val cur = dialog ?: return
        dialog = cur.copy(inputInitial = value.take(cur.inputMaxLength))
        inputErrorVisible = false
    }

    fun submitDialogInput() {
        val cur = dialog ?: return
        val text = cur.inputInitial ?: return
        if (!cur.inputValidate(text)) {
            inputErrorVisible = true
            return
        }
        val primary = cur.actions.lastOrNull { it.role == MochiDialogActionRole.Primary } ?: return
        primary.onClick()
    }

    /** MochiDialog 点击任意按钮后都会调用 onDismissRequest；校验失败时用它吞掉这一次关闭。 */
    fun consumeSuppressDismiss(): Boolean {
        if (!suppressNextDismiss) return false
        suppressNextDismiss = false
        return true
    }

    fun dismissDialog() {
        dialog = null
        inputErrorVisible = false
        suppressNextDismiss = false
    }

    fun showInput(initial: String, placeholder: String, maxLength: Int, title: String, message: String? = null, okLabel: String, validate: (String) -> Boolean, error: String, onOk: (String) -> Unit) {
        inputErrorVisible = false
        suppressNextDismiss = false
        dialog = DialogSpec(
            title = title, message = message, actions = listOf(
                DialogAction("取消", MochiDialogActionRole.Cancel) { dismissDialog() },
                DialogAction(okLabel, MochiDialogActionRole.Primary) {
                    val v = dialog?.inputInitial ?: ""
                    if (validate(v)) {
                        dismissDialog(); onOk(v)
                    } else {
                        // 与旧版 inputDialog 一致：点确定时才显示校验错误，且不关闭弹窗
                        inputErrorVisible = true
                        suppressNextDismiss = true
                    }
                },
            ),
            inputInitial = initial, inputPlaceholder = placeholder, inputMaxLength = maxLength,
            inputValidate = validate, inputError = error,
        )
    }

    fun renameSave(kind: String, save: Any) {
        val curName: String; val created: Long; val setter: (String) -> Unit
        when (kind) {
            "quiz" -> { val s = save as QuizSave; curName = s.name; created = s.createdAt; setter = { s.name = it } }
            "knowledge" -> { val s = save as KnowledgeSave; curName = s.name; created = s.createdAt; setter = { s.name = it } }
            else -> { val s = save as TermSave; curName = s.name; created = s.createdAt; setter = { s.name = it } }
        }
        showInput(
            initial = curName, placeholder = Text.time(created), maxLength = 24,
            title = "重命名存档", message = null, okLabel = "保存",
            validate = { it.length <= 24 }, error = "输入无效",
        ) { v ->
            setter(v.trim().take(24)); commit()
        }
    }

    fun isPinned(save: Any): Boolean = when (save) {
        is QuizSave -> save.pinned
        is KnowledgeSave -> save.pinned
        else -> (save as TermSave).pinned
    }

    fun togglePin(kind: String, save: Any) {
        when (save) {
            is QuizSave -> save.pinned = !save.pinned
            is KnowledgeSave -> save.pinned = !save.pinned
            else -> (save as TermSave).pinned = !(save as TermSave).pinned
        }
        commit()
    }

    fun deleteSave(kind: String, save: Any) {
        when (save) {
            is QuizSave -> state.quizSaves.remove(save)
            is KnowledgeSave -> state.knowledgeSaves.remove(save)
            else -> state.termSaves.remove(save)
        }
        commit()
    }

    fun saveDisplayName(save: Any): String = when (save) {
        is QuizSave -> Text.displayName(save.name, save.createdAt)
        is KnowledgeSave -> Text.displayName(save.name, save.createdAt)
        else -> Text.displayName((save as TermSave).name, save.createdAt)
    }

    fun moreSave(kind: String, save: Any) {
        val name = saveDisplayName(save)
        val pinned = isPinned(save)
        dialog = DialogSpec(
            title = name,
            actions = listOf(
                DialogAction(if (pinned) "取消置顶" else "置顶", MochiDialogActionRole.Default) { dialog = null; togglePin(kind, save) },
                DialogAction("重命名", MochiDialogActionRole.Default) { dialog = null; renameSave(kind, save) },
                DialogAction("删除", MochiDialogActionRole.Destructive) {
                    dialog = null
                    showConfirm("删除存档", "确定删除「$name」吗？此操作无法撤销。", "删除", true) { deleteSave(kind, save) }
                },
                DialogAction("取消", MochiDialogActionRole.Cancel) { dialog = null },
            ),
        )
    }

    fun exportBackup(scope: CoroutineScope) {
        scope.launch {
            try {
                downloadText(makeBackupJson(state), backupFileName())
                toast("已导出备份")
            } catch (e: Exception) {
                showInfo("导出失败", e.message ?: "无法创建备份文件。", "知道了")
            }
        }
    }

    fun requestImport(scope: CoroutineScope) {
        scope.launch {
            try {
                val file = pickBackupFile()
                if (file == null) return@launch
                if (file.size > 5L * 1024L * 1024L) throw IllegalArgumentException("备份文件超过 5MB，无法导入。")
                val remote = parseBackup(file.text)
                val total = remote.quizSaves.size + remote.knowledgeSaves.size + remote.termSaves.size
                pendingImport = remote
                importError = null
                dialog = DialogSpec(
                    title = "导入数据",
                    message = "备份包含 ${remote.questionRecords.size} 道题的答题记录、$total 个存档。\n\n覆盖导入：替换本机全部数据（含设置）。\n融合导入：累加答题记录；同一 ID 的存档保留较新的一份；保留本机设置。",
                    actions = listOf(
                        DialogAction("取消", MochiDialogActionRole.Cancel) { dialog = null; pendingImport = null },
                        DialogAction("覆盖导入", MochiDialogActionRole.Destructive) {
                            dialog = null; pendingImport = null; applyImport(remote, true)
                        },
                        DialogAction("融合导入", MochiDialogActionRole.Primary) {
                            dialog = null; pendingImport = null; applyImport(remote, false)
                        },
                    ),
                )
            } catch (e: Exception) {
                importError = e.message ?: "无法读取所选文件。"
                showInfo("导入失败", importError!!, "知道了")
            }
        }
    }

    private fun applyImport(remote: AppState, overwrite: Boolean) {
        state = applyBackupImport(state, remote, overwrite)
        commit()
        val msg = "已${if (overwrite) "覆盖导入" else "融合导入"}：${state.questionRecords.size} 道题的答题记录、${state.quizSaves.size} 个刷题存档、${state.knowledgeSaves.size} 个知识点存档、${state.termSaves.size} 个名词存档。"
        showInfo("导入成功", msg)
    }

    fun sendForm(scope: CoroutineScope, type: String, content: String, contact: String, files: List<PickedFile> = emptyList()) {
        scope.launch {
            busy = true
            try {
                val fields = baseFormFields(type).toMutableList()
                if (type == "feedback") fields.add("反馈内容" to content.trim())
                else fields.add("勘误/新增说明" to content.trim().ifEmpty { "（未填写，见附件）" })
                val c = contact.trim()
                if (c.isNotEmpty()) {
                    fields.add("联系方式" to c)
                    if (Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(c)) fields.add("_replyto" to c)
                }
                if (type == "bank" && files.isNotEmpty()) fields.add("附件数量" to files.size.toString())
                val text = submitForm(fields, files)
                val data = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
                val message = (data?.get("message")?.toString()?.trim('"') ?: text).take(800)
                val success = data?.get("success")?.toString()?.equals("true", ignoreCase = true) == true
                val activation = Regex("activat|激活", RegexOption.IGNORE_CASE).containsMatchIn(message)
                val successText = if (type == "feedback") "已发送，谢谢你的反馈。" else "已发送，谢谢你的勘误/新增。"
                when {
                    success -> showInfo("已发送", message.ifEmpty { successText })
                    activation -> showInfo(
                        "请先激活表单",
                        "FormSubmit 首次使用需要邮箱确认：激活邮件已经发到作者邮箱。打开邮件点击激活链接后，回到这里再发送一次即可。",
                        "知道了",
                    )
                    else -> showInfo("发送失败", message.ifEmpty { "请检查网络后重试。" }, "知道了")
                }
            } catch (e: Exception) {
                showInfo("发送失败", e.message ?: "请检查网络后重试。", "知道了")
            } finally {
                busy = false
            }
        }
    }

    fun clearRecords() {
        val count = state.questionRecords.size
        if (count == 0) { toast("还没有答题记录"); return }
        showConfirm("清除答题记录", "确定清除全部答题记录吗？此操作无法撤销。", "清除", true) {
            state.questionRecords.clear(); commit(); toast("答题记录已清除")
        }
    }

    fun clearSaves(kind: String) {
        val key = when (kind) {
            "quiz" -> state.quizSaves; "knowledge" -> state.knowledgeSaves; else -> state.termSaves
        }
        if (key.isEmpty()) return
        val label = when (kind) { "quiz" -> "刷题"; "knowledge" -> "知识点"; else -> "名词解释" }
        showConfirm("删除全部$label" + "存档", "删除后无法恢复，确定继续吗？", "删除", true) {
            when (kind) {
                "quiz" -> state.quizSaves.clear()
                "knowledge" -> state.knowledgeSaves.clear()
                else -> state.termSaves.clear()
            }
            commit(); toast("已删除全部存档")
        }
    }
}

fun dateNow(): Double = js("Date.now()")
fun jsRandom(): Double = js("Math.random()")
fun formatDate(ts: Double): String = js(
    """(() => {
        const d = new Date(ts);
        const p = n => String(n).padStart(2, '0');
        return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate()) + ' ' +
               p(d.getHours()) + ':' + p(d.getMinutes()) + ':' + p(d.getSeconds());
    })()""",
)
fun currentTimeMillis(): Long = dateNow().toLong()
