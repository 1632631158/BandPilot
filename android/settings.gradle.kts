pluginManagement {
    // 国内本机优先走镜像；GitHub Actions 等 CI 环境优先官方仓库，避免第三方镜像 502 导致云端构建失败。
    val preferDomesticMirrors = System.getenv("CI").isNullOrBlank()
    repositories {
        if (preferDomesticMirrors) {
            maven { url = uri("https://maven.aliyun.com/repository/public") }
            maven { url = uri("https://maven.aliyun.com/repository/google") }
            maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        val preferDomesticMirrors = System.getenv("CI").isNullOrBlank()
        if (preferDomesticMirrors) {
            maven { url = uri("https://maven.aliyun.com/repository/public") }
            maven { url = uri("https://maven.aliyun.com/repository/google") }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "BandPilot"
include(":app")
