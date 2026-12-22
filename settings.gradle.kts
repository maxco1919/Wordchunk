// 国内开发机默认走阿里云镜像优先：直连 dl.google.com / repo1.maven.org 时偶发下载中断。
// GitHub Actions 等 CI 环境设置 CI=true，改用官方仓库，避免海外 runner 访问国内镜像不稳定。
pluginManagement {
    val useMirror = System.getenv("CI").isNullOrBlank()
    repositories {
        if (useMirror) {
            maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
            maven { url = uri("https://maven.aliyun.com/repository/google") }
            maven { url = uri("https://maven.aliyun.com/repository/public") }
        }

        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    val useMirror = System.getenv("CI").isNullOrBlank()
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (useMirror) {
            maven { url = uri("https://maven.aliyun.com/repository/google") }
            maven { url = uri("https://maven.aliyun.com/repository/public") }
        }

        google()
        mavenCentral()
    }
}

rootProject.name = "WordChunk"
include(":app")
