package com.dsh.junli.webexp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsString
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.w3c.fetch.Response
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucide
import ui.feice.mochi.ios.MochiIosTheme
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiLargeTitleScaffold
import ui.feice.mochi.platform.MochiViewport
import ui.feice.mochi.platform.loadWebResource
import ui.feice.mochi.platform.preloadWebResources
import ui.feice.mochi.platform.readBundledResource
import ui.feice.mochi.theme.MochiTextStyles
import ui.feice.mochi.theme.defaultTextStyles

private val startupResources = listOf(
    "mochi-icons/lucide.txt",
    "mochi-icons/lucide-index.txt",
    "mochi-icons/lucide-aliases.txt",
    "mochi-icons/lucide-zh.txt",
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

@Serializable
private data class Question(
    val id: Int,
    val chapter: String,
    val type: String,
    val stem: String,
    val options: List<String>,
    val answers: List<Int>,
)

private val json = Json { ignoreUnknownKeys = true }

@OptIn(ExperimentalWasmJsInterop::class)
private suspend fun loadQuestions(): List<Question> {
    val response = window.fetch("data/questions.json").await<Response>()
    check(response.ok) { "题库加载失败: ${response.status}" }
    val text = response.text().await<JsString>().toString()
    return json.decodeFromString<List<Question>>(text)
}

fun main() {
    MainScope().launch {
        preloadWebResources(startupResources)
        MochiLucide.preload()
        val questions = loadQuestions()
        MochiViewport("mochi") {
            MochiIosTheme(pureBlackDark = false, textStyles = appTextStyles()) {
                LoadCommonHanzi()
                QuizPrototype(questions)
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

@Composable
private fun QuizPrototype(questions: List<Question>) {
    var index by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf<Int?>(null) }
    val q = questions[index.coerceAtMost(questions.lastIndex)]
    val answered = selected != null

    MochiLargeTitleScaffold(title = "军理刷题 · Mochi 原型") {
        MochiListSection {
            MochiListRow(
                title = q.stem,
                subtitle = "${q.chapter} · 第 ${index + 1} / ${questions.size} 题",
            )
        }
        MochiListSection {
            q.options.forEachIndexed { i, text ->
                val isCorrect = q.answers.contains(i)
                MochiListRow(
                    title = text,
                    checked = selected == i,
                    subtitle = if (answered && isCorrect) "正确答案" else null,
                    onClick = { if (!answered) selected = i },
                )
            }
        }
        MochiListSection {
            MochiListRow(title = "上一题", onClick = {
                if (index > 0) { index--; selected = null }
            })
            MochiListRow(title = "下一题", onClick = {
                if (index < questions.lastIndex) { index++; selected = null }
            })
        }
        Text("已加载 ${questions.size} 道真实题目 · Wasm + Mochi Compose")
    }
}
