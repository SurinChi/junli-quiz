import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        binaries.executable()
    }

    sourceSets {
        val wasmJsMain by getting {
            dependencies {
                implementation("org.jetbrains.compose.ui:ui:1.12.2")
                implementation("org.jetbrains.compose.foundation:foundation:1.12.2")
                implementation("org.jetbrains.compose.animation:animation:1.12.2")
                implementation("org.jetbrains.compose.material3:material3:1.12.0-alpha03")
                implementation("org.jetbrains.compose.runtime:runtime:1.12.2")
                implementation("ui.feice.mochi:mochi-compose-web")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
                implementation("org.jetbrains.kotlinx:kotlinx-collections-immutable:0.3.8")
            }
        }
    }
}

// 复用生产版题库与上游 Mochi 网页字体/图标资源（仅本地实验，不改动生产文件）
tasks.named<ProcessResources>("wasmJsProcessResources") {
    from(rootProject.layout.projectDirectory.dir("../../data")) {
        into("data")
    }
    from(rootProject.layout.projectDirectory.dir("upstream/example-web/resources")) {
        into("mochi-resources")
    }
    from(rootProject.layout.projectDirectory.dir("upstream/example/src/commonMain/composeResources/files")) {
        into("mochi-resources/files")
    }
    from(rootProject.layout.projectDirectory.dir("upstream/mochi-icons/src/androidMain/assets")) {
        into("mochi-resources")
    }
}
