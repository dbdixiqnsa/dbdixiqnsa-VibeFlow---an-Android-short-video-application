pluginManagement {
    repositories {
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
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") } // 添加JitPack仓库以支持UCrop
        // 腾讯地图SDK Maven仓库 - 官方公开仓库
        maven { url = uri("https://mirrors.tencent.com/repository/maven/tencent_public/") }
        flatDir {
            dirs("app/libs")
        }
    }
}

rootProject.name = "android_app"
include(":app")
