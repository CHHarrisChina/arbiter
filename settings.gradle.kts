pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
        // Shevery-API 官方 Maven 仓库（raw.githubusercontent 不可直连，走 ghproxy 镜像）
        maven("https://gh-proxy.com/https://raw.githubusercontent.com/HmnDev-Tech/Shevery-API/maven")
    }
}
rootProject.name = "exploit-ui"
include(":app")
