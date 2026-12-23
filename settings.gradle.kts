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

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
    val exolveToken = System.getenv("EXOLVE_TOKEN") ?: System.getenv("GH_TOKEN") ?: ""
    val exolveUser = System.getenv("GH_USERNAME") ?: ""
    if (exolveToken.isNotBlank()) {
      maven {
        url = uri("https://maven.pkg.github.com/mtsexolve/mobile-voice-sdk")
        credentials {
          username = exolveUser
          password = exolveToken
        }
      }
    }
  }
}

rootProject.name = "Arama"

include(":app")
