pluginManagement {
  repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
  versionCatalogs {
    create("playstore") {
      from(files("gradle/libs.playstore.versions.toml"))
    }
  }
}

rootProject.name = "biciradar"

include(":shared:core")
include(":shared:ios-export")
include(":shared:mobile-ui")
include(":shared:test-utils")
include(":shared:watch-export")
include(":androidApp")
include(":macrobenchmark")
include(":wearApp")
include(":desktopApp")
