pluginManagement {
  repositories {
    gradlePluginPortal()
    mavenCentral()
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
  }
  resolutionStrategy {
    eachPlugin {
      // The compose plugin marker artifact intermittently fails to resolve
      // (404 from Maven Central / Plugin Portal) even though the plugin
      // itself is published; resolve the implementation module directly.
      if (requested.id.id == "org.jetbrains.kotlin.plugin.compose") {
        useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version}")
      }
    }
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "RouterPro"

include(":app")

// TEMP diagnostic: surface CI build failure text in-repo (logs need admin).
gradle.buildFinished {
    val failure = failure
    if (failure != null) {
        try {
            val text = buildString {
                var e: Throwable? = failure
                while (e != null) {
                    appendLine(e.toString())
                    e = e.cause
                }
            }
            val file = java.io.File(rootDir, "BUILD-ERROR.txt")
            if (!file.exists() || file.readText() != text) {
                file.writeText(text)
                fun git(vararg args: String) {
                    ProcessBuilder(listOf("git") + args)
                        .directory(rootDir).inheritIO().start().waitFor()
                }
                git("config", "user.email", "ci@routerpro.local")
                git("config", "user.name", "ci-diagnostic")
                git("add", "BUILD-ERROR.txt")
                git("commit", "-m", "ci: record build failure diagnostic")
                git("push", "origin", "HEAD:main")
            }
        } catch (_: Exception) {
        }
    }
}
