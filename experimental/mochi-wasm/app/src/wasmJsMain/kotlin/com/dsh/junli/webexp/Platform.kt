package com.dsh.junli.webexp

import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlinx.coroutines.async
import kotlinx.coroutines.await
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.w3c.fetch.Response
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsString
import kotlin.js.Promise

fun localStorageGet(key: String): String? = try { localStorage.getItem(key) } catch (_: Exception) { null }
fun localStorageSet(key: String, value: String) { try { localStorage.setItem(key, value) } catch (_: Exception) {} }
fun localStorageRemove(key: String) { try { localStorage.removeItem(key) } catch (_: Exception) {} }

@OptIn(ExperimentalWasmJsInterop::class)
internal suspend fun fetchText(url: String): String {
    val response = window.fetch(url).await<Response>()
    if (!response.ok) throw IllegalStateException("加载失败 HTTP ${response.status}: $url")
    return response.text().await<JsString>().toString()
}

suspend fun loadBank() {
    // 优先使用上次已生效的云题库；否则退回随站点发布的静态题库
    val cloud = activeBank()
    if (cloud != null) {
        Bank.questions = cloud.questions
        Bank.knowledge = cloud.knowledge
        Bank.terms = cloud.terms
        return
    }
    coroutineScope {
        val questions = async { fetchText("data/questions.json") }
        val knowledge = async { fetchText("data/knowledge.json") }
        val terms = async { fetchText("data/terms.json") }
        Bank.questions = apiJson.decodeFromString<List<Question>>(questions.await())
        Bank.knowledge = apiJson.decodeFromString<List<Knowledge>>(knowledge.await())
        Bank.terms = apiJson.decodeFromString<List<Term>>(terms.await())
    }
}

@Serializable
data class PickedFile(
    val name: String,
    val size: Long,
    val text: String = "",
    val index: Int = -1,
    val lastModified: Double = 0.0,
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun pickFilesPromise(accept: String, multiple: Boolean, withText: Boolean): Promise<JsString> = js(
    """(async () => {
        const input = document.createElement('input');
        input.type = 'file';
        input.accept = accept;
        input.multiple = multiple;
        input.style.display = 'none';
        document.body.appendChild(input);
        const files = await new Promise(resolve => {
            input.addEventListener('change', () => resolve(Array.from(input.files || [])));
            input.click();
        });
        input.remove();
        globalThis.__junliFiles = files;
        const out = [];
        for (let i = 0; i < files.length; i++) {
            const f = files[i];
            out.push({
                name: f.name,
                size: f.size,
                text: withText ? await f.text() : '',
                index: i,
                lastModified: f.lastModified || 0
            });
        }
        return JSON.stringify(out);
    })()""",
)

@OptIn(ExperimentalWasmJsInterop::class)
private suspend fun pickFilesRaw(accept: String, multiple: Boolean, withText: Boolean): String =
    pickFilesPromise(accept, multiple, withText).await<JsString>().toString()

suspend fun pickBackupFile(): PickedFile? = apiJson.decodeFromString<List<PickedFile>>(pickFilesRaw(".json,application/json,text/plain", false, true)).firstOrNull()
suspend fun pickAttachments(): List<PickedFile> = apiJson.decodeFromString<List<PickedFile>>(pickFilesRaw("*/*", true, false))

fun downloadText(text: String, filename: String): Boolean = js(
    """(() => {
        const blob = new Blob([text], { type: 'application/json' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = filename;
        document.body.appendChild(a);
        a.click();
        a.remove();
        setTimeout(() => URL.revokeObjectURL(url), 1500);
        return true;
    })()""",
)

fun openExternal(url: String): Boolean = js("window.open(url, '_blank', 'noopener') !== null")

/** 在当前标签页打开（异步回调里避免被弹窗拦截）。 */
fun openSameTab(url: String): Boolean = js("(location.href = url, true)")

// ---------- Android 客户端下载（逻辑与 Android 端 UpdateChecker 一致） ----------

const val ANDROID_RELEASES_URL = "https://gitee.com/surinchi/junli-quiz-releases"
private const val ANDROID_RELEASES_API =
    "https://gitee.com/api/v5/repos/surinchi/junli-quiz-releases/releases?direction=desc&per_page=30"

data class AndroidRelease(val versionName: String, val fileName: String, val downloadUrl: String, val notes: String)

private val webUserAgent: String = js("navigator.userAgent")

fun isAndroidUserAgent(): Boolean = webUserAgent.contains("Android", ignoreCase = true)

private fun parseVersion(text: String): List<Int>? {
    val match = Regex("\\d+(?:\\.\\d+)*").find(text) ?: return null
    return match.value.split('.').mapNotNull { it.toIntOrNull() }
}

private fun compareVersion(a: List<Int>, b: List<Int>): Int {
    val size = maxOf(a.size, b.size)
    for (i in 0 until size) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x.compareTo(y)
    }
    return 0
}

/** 读取 Gitee 发行版，取最新的非预览版里带 .apk 附件的版本（与 Android 端 UpdateChecker.fetchLatest 相同规则）。 */
suspend fun fetchLatestAndroidRelease(): AndroidRelease {
    val list = apiJson.parseToJsonElement(fetchText(ANDROID_RELEASES_API)).jsonArray
    if (list.isEmpty()) throw IllegalStateException("Gitee 仓库还没有发布版本")
    var bestVersion: List<Int>? = null
    var best: AndroidRelease? = null
    for (item in list) {
        val release = item.jsonObject
        val prerelease = release["prerelease"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() == true
        if (prerelease) continue
        val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull ?: ""
        val name = release["name"]?.jsonPrimitive?.contentOrNull ?: ""
        val version = parseVersion(tag) ?: parseVersion(name) ?: continue
        val assets = runCatching { release["assets"]?.jsonArray }.getOrNull() ?: continue
        var apkName: String? = null
        var apkUrl: String? = null
        for (a in assets) {
            val asset = runCatching { a.jsonObject }.getOrNull() ?: continue
            val n = asset["name"]?.jsonPrimitive?.contentOrNull ?: ""
            val u = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull?.trim() ?: ""
            if (n.endsWith(".apk", ignoreCase = true) && u.isNotEmpty()) {
                apkName = n
                apkUrl = u
                break
            }
        }
        if (apkName == null || apkUrl == null) continue
        if (bestVersion == null || compareVersion(version, bestVersion) > 0) {
            bestVersion = version
            best = AndroidRelease(
                versionName = tag.trim().trimStart('v', 'V').ifEmpty { name },
                fileName = apkName,
                downloadUrl = apkUrl,
                notes = (release["body"]?.jsonPrimitive?.contentOrNull ?: "").trim().take(800),
            )
        }
    }
    return best ?: throw IllegalStateException("还没有找到带 APK 附件的发行版")
}

/** 直接触发浏览器下载最新 APK（Gitee 发行版附件直链）。 */
fun startAndroidDownload(url: String): Boolean = openSameTab(url)

/** 切回旧版：保留当前 hash 路由，旧版完整位于 ./legacy/。 */
fun openLegacySite(): Boolean = js("(location.href = './legacy/' + (location.hash || '#/practice'), true)")

@OptIn(ExperimentalWasmJsInterop::class)
private fun submitFormPromise(fieldsJson: String, fileIndexesJson: String, endpoint: String): Promise<JsString> = js(
    """(async () => {
        const fd = new FormData();
        for (const [k, v] of JSON.parse(fieldsJson)) fd.append(k, v);
        const pool = globalThis.__junliFiles || [];
        for (const i of JSON.parse(fileIndexesJson)) {
            const f = pool[i];
            if (f) fd.append('attachment', f, f.name);
        }
        const res = await fetch(endpoint, {
            method: 'POST',
            body: fd,
            headers: { Accept: 'application/json' }
        });
        return await res.text();
    })()""",
)

@OptIn(ExperimentalWasmJsInterop::class)
suspend fun submitForm(fields: List<Pair<String, String>>, files: List<PickedFile> = emptyList()): String =
    submitFormPromise(
        apiJson.encodeToString(fields),
        apiJson.encodeToString(files.map { it.index }),
        FORM_ENDPOINT,
    ).await<JsString>().toString()

// ---------- hash 路由 ----------

@Serializable
data class Route(val name: String, val params: List<String> = emptyList())

private fun jsDecodeUri(s: String): String = js("decodeURIComponent(s)")

fun parseRoute(): Route {
    val raw = window.location.hash.removePrefix("#/").removePrefix("#")
    val parts = raw.split("/").filter { it.isNotEmpty() }.map { runCatching { jsDecodeUri(it) }.getOrDefault(it) }
    if (parts.isEmpty()) return Route("practice")
    return when (parts[0]) {
        "mode" -> if (parts.size > 1 && parts[1] in Text.modeOrder) Route("mode", listOf(parts[1])) else Route("practice")
        "quiz", "result", "review" -> if (parts.size > 1) Route(parts[0], listOf(parts[1])) else Route("practice")
        "knowledge" -> if (parts.size > 2 && parts[1] == "run") Route("knowledgeRun", listOf(parts[2])) else Route("knowledge")
        "terms" -> if (parts.size > 2 && parts[1] == "run") Route("termRun", listOf(parts[2])) else Route("terms")
        in setOf("practice", "knowledge", "terms", "search", "settings", "licenses", "agreement", "feedback", "bankUpdate") -> Route(parts[0])
        else -> Route("practice")
    }
}

private fun replaceHash(hash: String): Unit = js("(history.replaceState({junli:1}, '', hash), window.dispatchEvent(new HashChangeEvent('hashchange')))")

fun navigate(hash: String) {
    Store.drawerOpen = false
    if (window.location.hash != hash) replaceHash(hash)
    Store.route = parseRoute()
}

fun baseFormFields(type: String): List<Pair<String, String>> = listOf(
    "_subject" to "军理刷题${if (type == "feedback") "网页反馈" else "网页题库勘误/新增"} · $APP_VERSION",
    "_template" to "table",
    "_captcha" to "false",
    "_url" to window.location.href.substringBefore('#'),
    "类型" to if (type == "feedback") "网页反馈" else "网页题库勘误/新增",
    "应用版本" to APP_VERSION,
    "题库版本" to currentBankVersion(),
    "题库题目数量" to Bank.questions.size.toString(),
    "设备 / 浏览器" to window.navigator.userAgent,
    "提交时间" to Text.time(currentTimeMillis()),
)
