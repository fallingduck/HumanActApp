pluginManagement {
    repositories {
        // 阿里云Gradle插件镜像
        maven(url = "https://maven.aliyun.com/repository/gradle-plugin")
        // 阿里云Google镜像
        maven(url = "https://maven.aliyun.com/repository/google")
        // 阿里云公共仓库
        maven(url = "https://maven.aliyun.com/repository/public")
        // 阿里云中央仓库
        maven(url = "https://maven.aliyun.com/repository/central")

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
        // 阿里云镜像仓库
        maven(url = "https://maven.aliyun.com/repository/google")
        maven(url = "https://maven.aliyun.com/repository/public")
        maven(url = "https://maven.aliyun.com/repository/central")
        maven(url = "https://maven.aliyun.com/repository/gradle-plugin")

        google()
        mavenCentral()
    }
}

rootProject.name = "HumanActivityRec"
include(":app")
 