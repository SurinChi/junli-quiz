package com.dsh.junli.webexp

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 题库云拉取更新（对齐 Android BankRepository.kt）：
 * 远端为 Gitee 仓库 surinchi/junli-quiz-data 的 main 分支；题库 JSON 含军事理论内容，
 * Gitee raw 返回 451 且无 CORS 头，统一走 OpenAPI contents 接口（base64，允许跨域）。
 * 下载先写入 staged，下次打开时提升为 active 并弹「题库已更新」公告；不触碰答题记录与存档。
 */

private const val API_CONTENTS = "https://gitee.com/api/v5/repos/surinchi/junli-quiz-data/contents"
private const val ACTIVE_KEY = "junli_bank_active_v1"
private const val STAGED_KEY = "junli_bank_staged_v1"
private const val NOTICE_KEY = "junli_bank_notice_v1"
private const val CHECK_AT_KEY = "junli_bank_check_at_v1"
private const val CHECK_INTERVAL_MS = 30L * 60L * 1000L
private const val MAX_FILE_BYTES = 8L * 1024L * 1024L
private val VERSION_REGEX = Regex("^\\d+(?:\\.\\d+)*$")

@Serializable
internal data class CloudBank(
    val version: String = "",
    val notes: String = "",
    val questions: List<Question> = emptyList(),
    val knowledge: List<Knowledge> = emptyList(),
    val terms: List<Term> = emptyList(),
)

@Serializable
data class BankNotice(val version: String = "", val notes: String = "")

private fun readBank(key: String): CloudBank? {
    val raw = localStorageGet(key) ?: return null
    return runCatching {
        apiJson.decodeFromString<CloudBank>(raw).takeIf {
            VERSION_REGEX.matches(it.version) &&
                it.questions.isNotEmpty() && it.knowledge.isNotEmpty() && it.terms.isNotEmpty()
        }
    }.getOrNull()
}

private fun writeBank(key: String, value: CloudBank): Boolean {
    val json = runCatching { apiJson.encodeToString(value) }.getOrNull() ?: return false
    localStorageSet(key, json)
    return true
}

internal fun activeBank(): CloudBank? = readBank(ACTIVE_KEY)
fun currentBankVersion(): String = activeBank()?.version ?: BANK_VERSION
fun pendingBankVersion(): String? = readBank(STAGED_KEY)?.version

/** 下次启动时调用：把完整 staged 提升为 active，记录待展示公告。 */
fun promoteStagedBank(): Boolean {
    val staged = readBank(STAGED_KEY)
    if (staged == null) {
        localStorageRemove(STAGED_KEY)
        return false
    }
    if (!writeBank(ACTIVE_KEY, staged)) return false
    localStorageSet(NOTICE_KEY, apiJson.encodeToString(BankNotice(staged.version, staged.notes)))
    localStorageRemove(STAGED_KEY)
    return true
}

fun consumeBankNotice(): BankNotice? {
    val raw = localStorageGet(NOTICE_KEY) ?: return null
    localStorageRemove(NOTICE_KEY)
    return runCatching {
        val obj = apiJson.parseToJsonElement(raw).jsonObject
        val version = obj["version"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val notes = obj["notes"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (VERSION_REGEX.matches(version)) BankNotice(version, notes) else null
    }.getOrNull()
}

fun compareBankVersions(a: String, b: String): Int {
    val left = a.split('.').map { it.toIntOrNull() ?: 0 }
    val right = b.split('.').map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(left.size, right.size)) {
        val diff = left.getOrElse(i) { 0 } - right.getOrElse(i) { 0 }
        if (diff != 0) return if (diff < 0) -1 else 1
    }
    return 0
}

private val BASE64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

private fun decodeBase64Utf8(input: String): String {
    val clean = input.filter { !it.isWhitespace() }
    val out = ByteArray(((clean.length + 3) / 4) * 3)
    var oi = 0
    var i = 0
    while (i + 3 < clean.length) {
        val v = (BASE64_CHARS.indexOf(clean[i]) shl 18) or
            (BASE64_CHARS.indexOf(clean[i + 1]) shl 12) or
            (BASE64_CHARS.indexOf(clean[i + 2]) shl 6) or
            BASE64_CHARS.indexOf(clean[i + 3])
        out[oi++] = (v shr 16).toByte()
        if (clean[i + 2] != '=') out[oi++] = (v shr 8).toByte()
        if (clean[i + 3] != '=') out[oi++] = v.toByte()
        i += 4
    }
    return out.decodeToString(0, oi).removePrefix("\uFEFF")
}

private suspend fun fetchGiteeText(path: String): String {
    val obj = apiJson.parseToJsonElement(fetchText("$API_CONTENTS/$path?ref=main")).jsonObject
    if (obj["type"]?.jsonPrimitive?.contentOrNull != "file" ||
        obj["encoding"]?.jsonPrimitive?.contentOrNull != "base64"
    ) throw IllegalStateException("题库接口返回格式不支持")
    val size = obj["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
    if (size != null && size > MAX_FILE_BYTES) throw IllegalStateException("题库文件过大")
    return decodeBase64Utf8(obj["content"]?.jsonPrimitive?.contentOrNull.orEmpty())
}

private fun checkIds(newIds: List<Int>, currentIds: List<Int>) {
    val unique = newIds.toSet()
    if (unique.size != newIds.size) throw IllegalStateException("远端题库存在重复 ID")
    if (!currentIds.all { unique.contains(it) }) {
        throw IllegalStateException("远端题库缺少已有条目 ID，已取消更新以保护答题记录")
    }
}

/** 后台检查并下载到 staged。current 为当前会话使用的题库，用于保护已有 ID。 */
suspend fun checkBankUpdate(current: Bank, force: Boolean = false): String? {
    // Gitee OpenAPI 对匿名请求有 WAF 频率限制，频繁刷新页面时 30 分钟内只检查一次
    val last = localStorageGet(CHECK_AT_KEY)?.toLongOrNull() ?: 0L
    if (!force && currentTimeMillis() - last < CHECK_INTERVAL_MS) return null
    localStorageSet(CHECK_AT_KEY, currentTimeMillis().toString())
    val manifestObj = apiJson.parseToJsonElement(fetchGiteeText("version.json")).jsonObject
    val version = manifestObj["version"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    if (!VERSION_REGEX.matches(version)) throw IllegalStateException("题库版本格式无效")
    val notes = manifestObj["notes"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    if (compareBankVersions(version, currentBankVersion()) <= 0) return null
    val staged = readBank(STAGED_KEY)
    if (staged != null && compareBankVersions(version, staged.version) <= 0) return staged.version

    val (qText, kText, tText) = coroutineScope {
        val q = async { fetchGiteeText("data/questions.json") }
        val k = async { fetchGiteeText("data/knowledge.json") }
        val t = async { fetchGiteeText("data/terms.json") }
        Triple(q.await(), k.await(), t.await())
    }
    val questions = apiJson.decodeFromString<List<Question>>(qText)
    val knowledge = apiJson.decodeFromString<List<Knowledge>>(kText)
    val terms = apiJson.decodeFromString<List<Term>>(tText)
    if (questions.isEmpty() || knowledge.isEmpty() || terms.isEmpty()) {
        throw IllegalStateException("远端题库为空或格式不正确")
    }
    checkIds(questions.map { it.id }, current.questions.map { it.id })
    checkIds(knowledge.map { it.id }, current.knowledge.map { it.id })
    checkIds(terms.map { it.id }, current.terms.map { it.id })

    if (!writeBank(STAGED_KEY, CloudBank(version, notes, questions, knowledge, terms))) {
        throw IllegalStateException("本地存储空间不足")
    }
    return version
}
