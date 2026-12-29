package com.dsh.junli.webexp

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

const val APP_VERSION = "1.22"
const val BANK_VERSION = "1.6"
const val STORAGE_KEY = "junli_web_v1"
const val DEFAULT_VERSION_KEY = "junli_default_version"
const val ANNOUNCEMENT_SEEN_KEY = "junli_announcement_seen"
const val FORM_ENDPOINT = "https://formsubmit.co/ajax/fefd9a52529fdb8abd5a26d33ed06ed4"
const val SITE_URL = "https://surinchi.github.io/junli-quiz/"
const val RANDOM_COUNT = 20
const val EXAM_COUNT = 100
const val EXAM_DURATION_MS = 30L * 60L * 1000L
const val MAX_ATTACHMENTS = 5
const val MAX_ATTACHMENT_BYTES = 10L * 1024L * 1024L

@Serializable
data class Question(
    val id: Int,
    val chapter: String,
    val type: String,
    val stem: String,
    val options: List<String>,
    val answers: List<Int>,
)

@Serializable
data class Knowledge(
    val id: Int,
    val chapter: String,
    val index: Int,
    val content: String,
)

@Serializable
data class Term(
    val id: Int,
    val term: String,
    val definition: String,
)

@Serializable
data class Settings(
    var autoAdvanceEnabled: Boolean = true,
    var autoAdvanceSeconds: Double = 0.7,
    var saveCardShowAccuracy: Boolean = true,
    var saveCardShowTime: Boolean = false,
    var saveCardShowStatus: Boolean = false,
    var saveCardShowProgress: Boolean = true,
    var instantSubmit: Boolean = false,
    var bankUpdateMode: String = "silent",
    var autoAdvanceDefaultMigrated: Boolean = true,
)

@Serializable
data class QuestionRecord(
    var attempts: Int = 0,
    var wrongs: Int = 0,
    var lastCorrect: Boolean? = null,
)

@Serializable
data class QuizSave(
    var id: String,
    var mode: String,
    var createdAt: Long = 0L,
    var updatedAt: Long = 0L,
    var pinned: Boolean = false,
    var timeSpentMs: Long = 0L,
    var name: String = "",
    var questionIds: MutableList<Int> = mutableListOf(),
    var answers: MutableMap<Int, MutableList<Int>> = mutableMapOf(),
    var submittedIds: MutableList<Int> = mutableListOf(),
    var index: Int = 0,
    var deadlineEpochMs: Long? = null,
    var completed: Boolean = false,
    var autoSubmitted: Boolean = false,
)

@Serializable
data class KnowledgeSave(
    var id: String,
    var createdAt: Long = 0L,
    var updatedAt: Long = 0L,
    var pinned: Boolean = false,
    var timeSpentMs: Long = 0L,
    var name: String = "",
    var masteredIds: MutableList<Int> = mutableListOf(),
    var currentId: Int? = null,
)

@Serializable
data class TermSave(
    var id: String,
    var createdAt: Long = 0L,
    var updatedAt: Long = 0L,
    var pinned: Boolean = false,
    var timeSpentMs: Long = 0L,
    var name: String = "",
    var seenIds: MutableList<Int> = mutableListOf(),
    var currentId: Int? = null,
    var rounds: Int = 0,
)

@Serializable
data class AppState(
    var onboarded: Boolean = false,
    var settings: Settings = Settings(),
    var questionRecords: MutableMap<Int, QuestionRecord> = mutableMapOf(),
    var quizSaves: MutableList<QuizSave> = mutableListOf(),
    var knowledgeSaves: MutableList<KnowledgeSave> = mutableListOf(),
    var termSaves: MutableList<TermSave> = mutableListOf(),
)

val apiJson = Json { ignoreUnknownKeys = true }

fun JsonPrimitive.asBoolOrNull(): Boolean? = content.toBooleanStrictOrNull()
fun JsonPrimitive.asIntOrNull(): Int? = content.toIntOrNull()
fun JsonPrimitive.asDoubleOrNull(): Double? = content.toDoubleOrNull()
fun JsonPrimitive.asLongOrNull(): Long? = content.toLongOrNull()

object Bank {
    var questions: List<Question> = emptyList()
    var knowledge: List<Knowledge> = emptyList()
    var terms: List<Term> = emptyList()
    val qById: Map<Int, Question> get() = questions.associateBy { it.id }
    val kById: Map<Int, Knowledge> get() = knowledge.associateBy { it.id }
    val tById: Map<Int, Term> get() = terms.associateBy { it.id }
}

private fun jsToFixed1(v: Double): String = js("v.toFixed(1)")
private fun jsRound1(n: Double): Double = js("Math.round(n * 10) / 10")

object Text {
    const val MODE_SEQUENTIAL = "sequential"
    const val MODE_RANDOM = "random"
    const val MODE_WRONG = "wrong"
    const val MODE_EXAM = "exam"
    val modeOrder = listOf(MODE_SEQUENTIAL, MODE_RANDOM, MODE_WRONG, MODE_EXAM)
    fun modeTitle(mode: String) = when (mode) {
        MODE_SEQUENTIAL -> "顺序练习"
        MODE_RANDOM -> "随机练习"
        MODE_WRONG -> "错题本"
        MODE_EXAM -> "模拟考试"
        else -> mode
    }
    fun modeSubtitle(mode: String) = when (mode) {
        MODE_SEQUENTIAL -> "按顺序逐题"
        MODE_RANDOM -> "随机 20 题"
        MODE_WRONG -> "历史错题"
        MODE_EXAM -> "100 题 · 30 分钟"
        else -> ""
    }
    fun modeGlyph(mode: String) = when (mode) {
        MODE_SEQUENTIAL -> "play"
        MODE_RANDOM -> "refresh-cw"
        MODE_WRONG -> "triangle-alert"
        MODE_EXAM -> "calendar"
        else -> "circle"
    }
    fun letters(answers: Collection<Int>) = answers.sorted().joinToString("、") { ('A'.code + it).toChar().toString() }
    fun pad2(n: Int) = n.toString().padStart(2, '0')
    fun time(ts: Long): String = formatDate(ts.toDouble())
    fun size(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> "${oneDecimal(bytes / (1024.0 * 1024.0))} MB"
        bytes >= 1024L -> "${oneDecimal(bytes / 1024.0)} KB"
        else -> "$bytes B"
    }
    // 与旧版 / Android 一致：四舍五入到一位小数、toFixed(1) 输出，避免浮点尾差
    fun oneDecimal(v: Double): String = jsToFixed1(v)
    fun uid(prefix: String): String {
        val rnd = (jsRandom() * 1_000_000.0).toInt().toString(36)
        return "$prefix${currentTimeMillis().toString(36)}$rnd"
    }
    fun <T> shuffle(list: List<T>): List<T> {
        val a = list.toMutableList()
        for (i in a.lastIndex downTo 1) {
            val j = (jsRandom() * (i + 1)).toInt()
            val t = a[i]; a[i] = a[j]; a[j] = t
        }
        return a
    }
    fun duration(ms: Long): String {
        val total = max(0, (ms / 1000).toInt())
        if (total < 60) return "${total}秒"
        val m = total / 60
        val s = total % 60
        return if (m < 60) "${m}分${s}秒" else "${m / 60}小时${m % 60}分"
    }
    fun clock(ms: Long): String {
        val total = max(0, ((ms + 999) / 1000).toInt())
        return "${pad2(total / 60)}:${pad2(total % 60)}"
    }
    fun displayName(name: String, createdAt: Long) = name.trim().ifEmpty { time(createdAt) }
    fun round1(n: Double): Double = jsRound1(n)
    fun clamp(n: Double, lo: Double, hi: Double) = min(hi, max(lo, n))
    fun clampInt(n: Int, lo: Int, hi: Int) = min(hi, max(lo, n))
    fun sameSet(a: List<Int>, b: List<Int>): Boolean {
        if (a.size != b.size) return false
        val x = a.sorted(); val y = b.sorted()
        return x == y
    }
}

// ---------- localStorage，兼容网页版 junli_web_v1 格式 ----------

fun loadAppState(): AppState {
    val raw = localStorageGet(STORAGE_KEY) ?: return AppState()
    return try {
        val parsed = apiJson.parseToJsonElement(raw).jsonObject
        val settingsEl = parsed["settings"]?.jsonObject
        val settings = Settings().apply {
            if (settingsEl != null) {
                autoAdvanceEnabled = settingsEl["autoAdvanceEnabled"]?.jsonPrimitive?.asBoolOrNull() ?: autoAdvanceEnabled
                autoAdvanceSeconds = settingsEl["autoAdvanceSeconds"]?.jsonPrimitive?.asDoubleOrNull() ?: autoAdvanceSeconds
                saveCardShowAccuracy = settingsEl["saveCardShowAccuracy"]?.jsonPrimitive?.asBoolOrNull() ?: saveCardShowAccuracy
                saveCardShowTime = settingsEl["saveCardShowTime"]?.jsonPrimitive?.asBoolOrNull() ?: saveCardShowTime
                saveCardShowStatus = settingsEl["saveCardShowStatus"]?.jsonPrimitive?.asBoolOrNull() ?: saveCardShowStatus
                saveCardShowProgress = settingsEl["saveCardShowProgress"]?.jsonPrimitive?.asBoolOrNull() ?: saveCardShowProgress
                instantSubmit = settingsEl["instantSubmit"]?.jsonPrimitive?.asBoolOrNull() ?: instantSubmit
                bankUpdateMode = settingsEl["bankUpdateMode"]?.jsonPrimitive?.contentOrNull ?: bankUpdateMode
                autoAdvanceDefaultMigrated = true
                if (settingsEl["autoAdvanceDefaultMigrated"]?.jsonPrimitive?.asBoolOrNull() != true &&
                    autoAdvanceSeconds == 3.0) autoAdvanceSeconds = 0.7
            }
        }
        val records = mutableMapOf<Int, QuestionRecord>()
        parsed["questionRecords"]?.jsonObject?.forEach { (k, v) ->
            val o = v.jsonObject
            records[k.toIntOrNull() ?: return@forEach] = QuestionRecord(
                attempts = o["attempts"]?.jsonPrimitive?.asIntOrNull() ?: 0,
                wrongs = o["wrongs"]?.jsonPrimitive?.asIntOrNull() ?: 0,
                lastCorrect = o["lastCorrect"]?.jsonPrimitive?.asBoolOrNull(),
            )
        }
        AppState(
            onboarded = parsed["onboarded"]?.jsonPrimitive?.asBoolOrNull() ?: false,
            settings = settings,
            questionRecords = records,
            quizSaves = parsed["quizSaves"]?.jsonArray?.mapNotNull { runCatching { apiJson.decodeFromJsonElement(QuizSave.serializer(), it) }.getOrNull() }?.toMutableList() ?: mutableListOf(),
            knowledgeSaves = parsed["knowledgeSaves"]?.jsonArray?.mapNotNull { runCatching { apiJson.decodeFromJsonElement(KnowledgeSave.serializer(), it) }.getOrNull() }?.toMutableList() ?: mutableListOf(),
            termSaves = parsed["termSaves"]?.jsonArray?.mapNotNull { runCatching { apiJson.decodeFromJsonElement(TermSave.serializer(), it) }.getOrNull() }?.toMutableList() ?: mutableListOf(),
        )
    } catch (_: Exception) {
        AppState()
    }
}

fun saveAppState(state: AppState) {
    localStorageSet(STORAGE_KEY, apiJson.encodeToString(AppState.serializer(), state))
}

fun sortSaves(list: List<QuizSave>) = list.sortedWith(compareByDescending<QuizSave> { it.pinned }.thenByDescending { it.updatedAt })
fun <T> sortNamedSaves(list: List<T>, pinned: (T) -> Boolean, updated: (T) -> Long) =
    list.sortedWith(compareByDescending<T> { pinned(it) }.thenByDescending { updated(it) })

// ---------- 备份格式：与 Android JunliBackup / 网页版 formatVersion=1 互通 ----------

private fun backupStamp(): String {
    val t = Text.time(currentTimeMillis())
    return t.substring(0, 10).replace("-", "") + "-" + t.substring(11).replace(":", "")
}
fun backupFileName() = "junli-quiz-backup-${backupStamp()}.json"

fun makeBackupJson(state: AppState): String {
    val s = state.settings
    val root = buildJsonObject {
        put("app", "junli-quiz")
        put("formatVersion", 1)
        put("exportedAt", currentTimeMillis())
        put("source", "web")
        putJsonObject("data") {
            putJsonObject("settings") {
                put("autoAdvanceEnabled", s.autoAdvanceEnabled)
                put("autoAdvanceSeconds", s.autoAdvanceSeconds)
                put("saveCardShowAccuracy", s.saveCardShowAccuracy)
                put("saveCardShowTime", s.saveCardShowTime)
                put("saveCardShowStatus", s.saveCardShowStatus)
                put("saveCardShowProgress", s.saveCardShowProgress)
                put("instantSubmit", s.instantSubmit)
            }
            putJsonObject("questionRecords") {
                state.questionRecords.forEach { (k, r) ->
                    putJsonObject(k.toString()) {
                        put("attempts", r.attempts); put("wrongs", r.wrongs)
                        if (r.lastCorrect != null) put("lastCorrect", r.lastCorrect!!)
                    }
                }
            }
            putJsonArray("quizSaves") {
                state.quizSaves.forEach { save ->
                    add(buildJsonObject {
                        put("id", save.id)
                        put("mode", save.mode.uppercase())
                        put("createdAt", save.createdAt); put("updatedAt", save.updatedAt)
                        put("pinned", save.pinned); put("timeSpentMillis", save.timeSpentMs)
                        putJsonArray("questionIds") { save.questionIds.forEach { add(it) } }
                        putJsonObject("answers") {
                            save.answers.forEach { (qid, chosen) -> putJsonArray(qid.toString()) { chosen.sorted().forEach { add(it) } } }
                        }
                        putJsonArray("submittedIds") { save.submittedIds.sorted().forEach { add(it) } }
                        put("index", save.index); put("completed", save.completed)
                        put("autoSubmitted", save.autoSubmitted); put("name", save.name)
                        save.deadlineEpochMs?.let { put("deadlineEpochMs", it) }
                    })
                }
            }
            putJsonArray("knowledgeSaves") {
                state.knowledgeSaves.forEach { save ->
                    add(buildJsonObject {
                        put("id", save.id); put("createdAt", save.createdAt); put("updatedAt", save.updatedAt)
                        put("pinned", save.pinned); put("timeSpentMillis", save.timeSpentMs)
                        putJsonArray("masteredIds") { save.masteredIds.sorted().forEach { add(it) } }
                        put("name", save.name)
                        save.currentId?.let { put("currentId", it) }
                    })
                }
            }
            putJsonArray("termSaves") {
                state.termSaves.forEach { save ->
                    add(buildJsonObject {
                        put("id", save.id); put("createdAt", save.createdAt); put("updatedAt", save.updatedAt)
                        put("pinned", save.pinned); put("timeSpentMillis", save.timeSpentMs)
                        putJsonArray("seenIds") { save.seenIds.sorted().forEach { add(it) } }
                        put("rounds", save.rounds); put("name", save.name)
                        save.currentId?.let { put("currentId", it) }
                    })
                }
            }
        }
    }
    return apiJson.encodeToString(JsonElement.serializer(), root)
}

private fun JsonElement?.asObjOrNull(): JsonObject? = this as? JsonObject
private fun JsonElement?.asArrOrNull(): JsonArray? = this as? JsonArray
private fun JsonElement?.primOrNull(): JsonPrimitive? = this as? JsonPrimitive

private fun readBackupBool(el: JsonElement?, def: Boolean): Boolean {
    val p = el.primOrNull() ?: return def
    if (p.isString) return def
    return p.asBoolOrNull() ?: def
}

private fun readBackupNumber(el: JsonElement?): Double? {
    val p = el.primOrNull() ?: return null
    if (p.isString) return null
    return p.content.toDoubleOrNull()?.takeIf { it.isFinite() }
}

private fun readBackupNonNegInt(el: JsonElement?, field: String): Long {
    val v = readBackupNumber(el)
    if (v == null || v < 0.0 || floor(v) != v) throw IllegalArgumentException("${field}不是有效的非负整数。")
    return v.toLong()
}

private fun readBackupPositive(el: JsonElement?, field: String): Long {
    val v = readBackupNumber(el)
    if (v == null || v <= 0.0) throw IllegalArgumentException("${field}无效。")
    return floor(v).toLong()
}

private fun readBackupIntList(el: JsonElement?, field: String): MutableList<Int> {
    if (el == null || el is JsonNull) return mutableListOf()
    val arr = el as? JsonArray ?: throw IllegalArgumentException("${field}不是数组。")
    val out = mutableListOf<Int>()
    for (item in arr) {
        val v = readBackupNonNegInt(item, field)
        if (v > Int.MAX_VALUE) throw IllegalArgumentException("${field}不是有效的非负整数。")
        out.add(v.toInt())
    }
    return out
}

private fun readBackupName(el: JsonElement?): String {
    val p = el.primOrNull() ?: return ""
    if (!p.isString) return ""
    return p.content.trim().take(24)
}

private fun readBackupString(el: JsonElement?): String = el.primOrNull()?.contentOrNull ?: ""

fun parseBackup(raw: String): AppState {
    val rootEl = try {
        apiJson.parseToJsonElement(raw)
    } catch (_: Exception) {
        throw IllegalArgumentException("备份文件不是有效的 JSON。")
    }
    val root = rootEl as? JsonObject ?: throw IllegalArgumentException("备份文件不是有效的 JSON 对象。")
    if (readBackupString(root["app"]) != "junli-quiz") throw IllegalArgumentException("这不是军理刷题导出的备份文件。")
    val version = readBackupNumber(root["formatVersion"])
    if (version == null || floor(version) != version || version < 1.0 || version > 1.0) throw IllegalArgumentException("不支持的备份格式版本。")
    val data = root["data"].asObjOrNull() ?: throw IllegalArgumentException("备份文件缺少 data 字段。")

    val settingsElRaw = data["settings"]
    val settings = if (settingsElRaw != null && settingsElRaw !is JsonNull) {
        val obj = settingsElRaw.asObjOrNull() ?: throw IllegalArgumentException("备份中的 settings 格式无效。")
        val secondsEl = obj["autoAdvanceSeconds"]
        val secondsRaw = if (secondsEl == null || secondsEl is JsonNull) 0.7 else readBackupNumber(secondsEl)
            ?: throw IllegalArgumentException("备份中的停留时间无效。")
        Settings(
            autoAdvanceEnabled = readBackupBool(obj["autoAdvanceEnabled"], true),
            autoAdvanceSeconds = Text.round1(Text.clamp(secondsRaw, 0.0, 10.0)),
            saveCardShowAccuracy = readBackupBool(obj["saveCardShowAccuracy"], true),
            saveCardShowTime = readBackupBool(obj["saveCardShowTime"], false),
            saveCardShowStatus = readBackupBool(obj["saveCardShowStatus"], false),
            saveCardShowProgress = readBackupBool(obj["saveCardShowProgress"], true),
            instantSubmit = readBackupBool(obj["instantSubmit"], false),
        )
    } else Settings()

    val records = mutableMapOf<Int, QuestionRecord>()
    val recordsEl = data["questionRecords"]
    if (recordsEl != null && recordsEl !is JsonNull) {
        val recordsObj = recordsEl.asObjOrNull() ?: throw IllegalArgumentException("备份中的 questionRecords 格式无效。")
        for ((k, v) in recordsObj) {
            val id = k.toIntOrNull()
            if (id == null || id < 0) throw IllegalArgumentException("备份中存在无效的题目记录 ID：$k")
            val o = v.asObjOrNull() ?: throw IllegalArgumentException("题目记录 $k 格式无效。")
            val attemptsEl = o["attempts"]
            val attempts = if (attemptsEl == null || attemptsEl is JsonNull) 0L else readBackupNonNegInt(attemptsEl, "题目记录 $k 的 attempts ")
            val wrongsEl = o["wrongs"]
            val wrongs = if (wrongsEl == null || wrongsEl is JsonNull) 0L else readBackupNonNegInt(wrongsEl, "题目记录 $k 的 wrongs ")
            val lastEl = o["lastCorrect"]
            val lastCorrect = when {
                lastEl == null || lastEl is JsonNull -> null
                readBackupNumber(lastEl) != null -> throw IllegalArgumentException("题目记录 $k 的 lastCorrect 无效。")
                (lastEl.primOrNull()?.isString == false) -> lastEl.primOrNull()?.asBoolOrNull()
                    ?: throw IllegalArgumentException("题目记录 $k 的 lastCorrect 无效。")
                else -> throw IllegalArgumentException("题目记录 $k 的 lastCorrect 无效。")
            }
            if (attempts > 0 || wrongs > 0 || lastCorrect != null) {
                records[id] = QuestionRecord(attempts.toInt(), wrongs.toInt(), lastCorrect)
            }
        }
    }

    fun parseSaveArray(field: String): List<JsonElement> {
        val el = data[field] ?: return emptyList()
        if (el is JsonNull) return emptyList()
        return el.asArrOrNull()?.toList() ?: throw IllegalArgumentException("备份中的 $field 不是数组。")
    }

    val quizSaves = parseSaveArray("quizSaves").mapIndexed { index, e ->
        val o = e.asObjOrNull() ?: throw IllegalArgumentException("刷题存档第 ${index + 1} 项格式无效。")
        val id = readBackupString(o["id"]).trim()
        if (id.isEmpty()) throw IllegalArgumentException("刷题存档第 ${index + 1} 项缺少 ID。")
        val rawMode = readBackupString(o["mode"]).lowercase()
        if (rawMode !in Text.modeOrder) throw IllegalArgumentException("刷题存档 $id 的模式无效。")
        val created = readBackupPositive(o["createdAt"], "刷题存档 $id 的创建时间")
        val updated = if (o["updatedAt"].let { it == null || it is JsonNull }) created
        else readBackupPositive(o["updatedAt"], "刷题存档 $id 的更新时间")
        val questionIds = readBackupIntList(o["questionIds"], "刷题存档 $id 的题目列表").distinct().toMutableList()
        if (questionIds.isEmpty()) throw IllegalArgumentException("刷题存档 $id 没有题目。")
        val answers = mutableMapOf<Int, MutableList<Int>>()
        val answersEl = o["answers"]
        if (answersEl != null && answersEl !is JsonNull) {
            val answersObj = answersEl.asObjOrNull() ?: throw IllegalArgumentException("刷题存档 $id 的答案格式无效。")
            for ((key, value) in answersObj) {
                val qid = key.toIntOrNull()
                if (qid == null || qid < 0) throw IllegalArgumentException("刷题存档 $id 的答案题目 ID 无效：$key")
                val chosen = readBackupIntList(value, "刷题存档 $id 的答案 $key").distinct().sorted().toMutableList()
                if (chosen.isNotEmpty()) answers[qid] = chosen
            }
        }
        val spentEl = o["timeSpentMillis"]
        val spent = if (spentEl == null || spentEl is JsonNull) 0L else readBackupNonNegInt(spentEl, "刷题存档 $id 的用时")
        val indexEl = o["index"]
        val idx = if (indexEl == null || indexEl is JsonNull) 0 else readBackupNonNegInt(indexEl, "刷题存档 $id 的当前题号").toInt()
        val deadlineEl = o["deadlineEpochMs"]
        val deadline = if (deadlineEl == null || deadlineEl is JsonNull) null
        else readBackupPositive(deadlineEl, "刷题存档 $id 的考试截止时间")
        QuizSave(
            id = id,
            mode = rawMode,
            createdAt = created,
            updatedAt = updated,
            pinned = readBackupBool(o["pinned"], false),
            timeSpentMs = spent,
            name = readBackupName(o["name"]),
            questionIds = questionIds,
            answers = answers,
            submittedIds = readBackupIntList(o["submittedIds"], "刷题存档 $id 的已提交题目").distinct().toMutableList(),
            index = idx,
            deadlineEpochMs = deadline,
            completed = readBackupBool(o["completed"], false),
            autoSubmitted = readBackupBool(o["autoSubmitted"], false),
        )
    }

    val knowledgeSaves = parseSaveArray("knowledgeSaves").mapIndexed { index, e ->
        val o = e.asObjOrNull() ?: throw IllegalArgumentException("知识点存档第 ${index + 1} 项格式无效。")
        val id = readBackupString(o["id"]).trim()
        if (id.isEmpty()) throw IllegalArgumentException("知识点存档第 ${index + 1} 项缺少 ID。")
        val created = readBackupPositive(o["createdAt"], "知识点存档 $id 的创建时间")
        val updated = if (o["updatedAt"].let { it == null || it is JsonNull }) created
        else readBackupPositive(o["updatedAt"], "知识点存档 $id 的更新时间")
        val spentEl = o["timeSpentMillis"]
        val spent = if (spentEl == null || spentEl is JsonNull) 0L else readBackupNonNegInt(spentEl, "知识点存档 $id 的用时")
        val curEl = o["currentId"]
        val cur = if (curEl == null || curEl is JsonNull) null
        else readBackupNonNegInt(curEl, "知识点存档 $id 的当前条目").toInt()
        KnowledgeSave(
            id = id,
            createdAt = created,
            updatedAt = updated,
            pinned = readBackupBool(o["pinned"], false),
            timeSpentMs = spent,
            name = readBackupName(o["name"]),
            masteredIds = readBackupIntList(o["masteredIds"], "知识点存档 $id 的已掌握列表").distinct().toMutableList(),
            currentId = cur,
        )
    }

    val termSaves = parseSaveArray("termSaves").mapIndexed { index, e ->
        val o = e.asObjOrNull() ?: throw IllegalArgumentException("名词存档第 ${index + 1} 项格式无效。")
        val id = readBackupString(o["id"]).trim()
        if (id.isEmpty()) throw IllegalArgumentException("名词存档第 ${index + 1} 项缺少 ID。")
        val created = readBackupPositive(o["createdAt"], "名词存档 $id 的创建时间")
        val updated = if (o["updatedAt"].let { it == null || it is JsonNull }) created
        else readBackupPositive(o["updatedAt"], "名词存档 $id 的更新时间")
        val spentEl = o["timeSpentMillis"]
        val spent = if (spentEl == null || spentEl is JsonNull) 0L else readBackupNonNegInt(spentEl, "名词存档 $id 的用时")
        val curEl = o["currentId"]
        val cur = if (curEl == null || curEl is JsonNull) null
        else readBackupNonNegInt(curEl, "名词存档 $id 的当前条目").toInt()
        val roundsEl = o["rounds"]
        val rounds = if (roundsEl == null || roundsEl is JsonNull) 0 else readBackupNonNegInt(roundsEl, "名词存档 $id 的轮数").toInt()
        TermSave(
            id = id,
            createdAt = created,
            updatedAt = updated,
            pinned = readBackupBool(o["pinned"], false),
            timeSpentMs = spent,
            name = readBackupName(o["name"]),
            seenIds = readBackupIntList(o["seenIds"], "名词存档 $id 的已看列表").distinct().toMutableList(),
            currentId = cur,
            rounds = rounds,
        )
    }

    return AppState(true, settings, records, quizSaves.toMutableList(), knowledgeSaves.toMutableList(), termSaves.toMutableList())
}

fun applyBackupImport(current: AppState, remote: AppState, overwrite: Boolean): AppState {
    val qIds = Bank.qById
    val kIds = Bank.kById
    val tIds = Bank.tById
    val remoteRecords = remote.questionRecords.filterKeys { it in qIds }.toMutableMap()
    val remoteQuiz = remote.quizSaves.mapNotNull { save ->
        val ids = save.questionIds.filter { it in qIds }.distinct()
        if (ids.isEmpty()) return@mapNotNull null
        val valid = ids.toSet()
        val orig = Text.clampInt(save.index, 0, max(0, save.questionIds.size - 1))
        val idx = Text.clampInt(save.questionIds.take(orig + 1).count { it in valid } - 1, 0, ids.lastIndex)
        save.copy(
            questionIds = ids.toMutableList(),
            answers = save.answers.filterKeys { it in valid }.toMutableMap(),
            submittedIds = save.submittedIds.filter { it in valid }.toMutableList(),
            index = idx,
        )
    }
    val remoteKnowledge = remote.knowledgeSaves.map { save ->
        val mastered = save.masteredIds.filter { it in kIds }.distinct().toMutableList()
        val set = mastered.toSet()
        var cur = save.currentId?.takeIf { it in kIds && it !in set }
        if (cur == null) cur = Bank.knowledge.firstOrNull { it.id !in set }?.id
        save.copy(masteredIds = mastered, currentId = cur)
    }
    val remoteTerms = remote.termSaves.mapNotNull { save ->
        val seen = save.seenIds.filter { it in tIds }.distinct().toMutableList()
        val cur = save.currentId?.takeIf { it in tIds } ?: seen.firstOrNull() ?: return@mapNotNull null
        if (cur !in seen) seen.add(cur)
        save.copy(seenIds = seen, currentId = cur)
    }
    if (overwrite) {
        return AppState(
            onboarded = true,
            settings = remote.settings,
            questionRecords = remoteRecords,
            quizSaves = remoteQuiz.toMutableList(),
            knowledgeSaves = remoteKnowledge.toMutableList(),
            termSaves = remoteTerms.toMutableList(),
        )
    }
    val records = current.questionRecords.toMutableMap()
    for ((k, incoming) in remoteRecords) {
        val old = records[k]
        records[k] = if (old == null) incoming else QuestionRecord(
            attempts = old.attempts + incoming.attempts,
            wrongs = old.wrongs + incoming.wrongs,
            lastCorrect = when {
                incoming.attempts > old.attempts -> incoming.lastCorrect
                incoming.attempts < old.attempts -> old.lastCorrect
                else -> incoming.lastCorrect ?: old.lastCorrect
            },
        )
    }
    fun <T> mergeSaves(local: List<T>, incoming: List<T>, id: (T) -> String, updated: (T) -> Long): MutableList<T> {
        val map = local.associateBy(id).toMutableMap()
        for (item in incoming) {
            val old = map[id(item)]
            if (old == null || updated(item) > updated(old)) map[id(item)] = item
        }
        return map.values.toMutableList()
    }
    return AppState(
        onboarded = true,
        settings = current.settings,
        questionRecords = records,
        quizSaves = mergeSaves(current.quizSaves, remoteQuiz, { it.id }, { it.updatedAt }),
        knowledgeSaves = mergeSaves(current.knowledgeSaves, remoteKnowledge, { it.id }, { it.updatedAt }),
        termSaves = mergeSaves(current.termSaves, remoteTerms, { it.id }, { it.updatedAt }),
    )
}
