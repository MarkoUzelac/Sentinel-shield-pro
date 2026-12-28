pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)

    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "sentinel-shield"
include(":app")
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

// Upgrade vulnerable transitive dependencies without adding unused libraries to the app.
// Register before projects are evaluated so both plugin classpaths and app configurations
// receive the same rules. Newer compatible versions are left unchanged.
gradle.beforeProject {
  val minimumVersions = mapOf(
    "org.bouncycastle:bcprov-jdk18on" to "1.85",
    "org.bouncycastle:bcpkix-jdk18on" to "1.85",
    "org.bouncycastle:bcutil-jdk18on" to "1.85",
    "org.bitbucket.b_c:jose4j" to "0.9.6",
    "org.jdom:jdom2" to "2.0.6.1",
    "org.apache.commons:commons-lang3" to "3.18.0",
    "org.apache.httpcomponents:httpclient" to "4.5.14"
  )

  fun isOlder(current: String, minimum: String): Boolean {
    val number = Regex("""^\d+(?:\.\d+)*""")
    val a = number.find(current)?.value?.split(".")?.map { it.toIntOrNull() ?: 0 } ?: return false
    val b = number.find(minimum)!!.value.split(".").map { it.toInt() }
    for (i in 0 until maxOf(a.size, b.size)) {
      val x = a.getOrElse(i) { 0 }
      val y = b.getOrElse(i) { 0 }
      if (x != y) return x < y
    }
    return false
  }

  val configureSecurity: ConfigurationContainer.() -> Unit = {
    configureEach {
      resolutionStrategy.eachDependency {
        val group = requested.group
        val name = requested.name
        val current = requested.version.orEmpty()
        val module = "$group:$name"
        var minimum = minimumVersions[module]

        if (module == "com.google.guava:guava") {
          minimum = if (current.endsWith("-android")) "33.7.2-android" else "33.7.2-jre"
        } else if (group == "io.netty" && current.startsWith("4.1.")) {
          minimum = "4.1.137.Final"
        }

        if (minimum != null && (current.isEmpty() || isOlder(current, minimum))) {
          useVersion(minimum)
          because("Security fixes for open Dependabot alerts")
        }
      }
    }
  }

  buildscript.configurations.configureSecurity()
  configurations.configureSecurity()
}
