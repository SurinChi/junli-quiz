dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "junli-mochi-wasm-experiment"
include(":app")

// 上游 Mochi Compose 的网页目标目前没有独立的 Maven 产物，
// 通过复合构建复用其 :web:mochi-compose（源码镜像构建，不修改上游）。
includeBuild("upstream") {
    dependencySubstitution {
        substitute(module("ui.feice.mochi:mochi-compose-web")).using(project(":web:mochi-compose"))
    }
}
