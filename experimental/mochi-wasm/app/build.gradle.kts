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

// 复用生产版题库；mochi-resources 只打包运行时真正用到的文件：
//   - 两款字体使用 tools/subset_fonts.py 生成的子集（fonts/，随仓库提交）
//   - 图标只需 lucide.txt + 别名表（不再调用 MochiLucide.preload()，不需要 index/zh 搜索目录）
// 上游示例里的 serif/mono/doto 字体、示例照片、头像等不再进入产物。
tasks.named<ProcessResources>("wasmJsProcessResources") {
    from(rootProject.layout.projectDirectory.dir("../../data")) {
        into("data")
    }
    from(rootProject.layout.projectDirectory.dir("fonts/noto_sans_common.ttf")) {
        into("mochi-resources/font")
    }
    from(rootProject.layout.projectDirectory.dir("fonts/noto_sans.ttf")) {
        into("mochi-resources/files/font")
    }
    from(rootProject.layout.projectDirectory.dir("upstream/mochi-icons/src/androidMain/assets/mochi-icons")) {
        include("lucide.txt", "lucide-aliases.txt", "LICENSE-lucide.txt")
        into("mochi-resources/mochi-icons")
    }
    from(rootProject.layout.projectDirectory.dir("upstream/example/src/commonMain/composeResources/files/raw/noto_sans_sc_license.txt")) {
        into("mochi-resources/files/raw")
    }
    // 抽屉底部作者 / 贡献者展示框使用的头像（复用仓库根目录 assets 里的原图）
    from(rootProject.layout.projectDirectory.dir("../../assets")) {
        include("avatar.png", "chunli.jpg")
        into("mochi-resources/files/avatars")
    }
}
