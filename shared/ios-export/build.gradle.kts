import org.jetbrains.kotlin.gradle.plugin.mpp.export.SwiftExportVisibility
import org.jetbrains.kotlin.gradle.swiftexport.ExperimentalSwiftExportDsl
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink

plugins {
  alias(libs.plugins.kotlin.multiplatform)
}

// Umbrella module for Swift export. It has no code of its own: it only depends on the
// shared modules so that they are exported in full while their own dependencies are only
// exported transitively (or hidden below).
kotlin {
  iosArm64()
  iosSimulatorArm64()

  applyDefaultHierarchyTemplate()

  sourceSets {
    commonMain.dependencies {
      api(project(":shared:core"))
      api(project(":shared:mobile-ui"))
    }
  }

  @OptIn(ExperimentalSwiftExportDsl::class)
  export {
    swift {
      moduleName = "Shared"
      xcodeIntegration {
        configure(project(":shared:core")) {
          moduleName = "Core"
          rootPackage = "com.gcaguilar.biciradar.core"
        }
        configure(project(":shared:mobile-ui")) {
          moduleName = "MobileUi"
          rootPackage = "com.gcaguilar.biciradar.mobileui"
        }
        configure(libs.androidx.lifecycle.viewmodel, SwiftExportVisibility.HIDDEN)
        configure("androidx.lifecycle:lifecycle-common", SwiftExportVisibility.HIDDEN)
        configure("androidx.lifecycle:lifecycle-viewmodel-savedstate", SwiftExportVisibility.HIDDEN)
        configure("androidx.savedstate:savedstate", SwiftExportVisibility.HIDDEN)
        configure("androidx.collection:collection", SwiftExportVisibility.HIDDEN)
        configure("org.jetbrains.androidx.navigation:navigation-common", SwiftExportVisibility.HIDDEN)
        configure("org.jetbrains.androidx.navigation:navigation-runtime", SwiftExportVisibility.HIDDEN)
        configure("androidx.navigation:navigation-common", SwiftExportVisibility.HIDDEN)
        configure("androidx.navigation:navigation-runtime", SwiftExportVisibility.HIDDEN)
        configure(libs.navigation.compose, SwiftExportVisibility.HIDDEN)
        configure("org.jetbrains.compose.ui:ui-graphics", SwiftExportVisibility.HIDDEN)
        configure("org.jetbrains.compose.ui:ui-unit", SwiftExportVisibility.HIDDEN)
        configure("org.jetbrains.compose.ui:ui-geometry", SwiftExportVisibility.HIDDEN)
        configure("org.jetbrains.compose.ui:ui-text", SwiftExportVisibility.HIDDEN)
        configure("org.jetbrains.compose.ui:ui-util", SwiftExportVisibility.HIDDEN)
        configure(libs.okio, SwiftExportVisibility.HIDDEN)
        configure(libs.ktor.client.core, SwiftExportVisibility.HIDDEN)
        configure(libs.sqldelight.runtime, SwiftExportVisibility.HIDDEN)
        configure(libs.serialization.json, SwiftExportVisibility.HIDDEN)
        configure(libs.metro.runtime, SwiftExportVisibility.HIDDEN)
      }
    }
  }
}

// Keep in sync with IPHONEOS_DEPLOYMENT_TARGET in apple/project.yml.
// Kotlin/Native otherwise emits its own default minimum (14.0 / 7.0), which clashes with the
// Xcode project and triggers "Overriding deployment version" warnings at link time.
val konanOsVersionMin = "-Xoverride-konan-properties=osVersionMin.ios_arm64=18.6;osVersionMin.ios_simulator_arm64=18.6"
tasks.withType<KotlinNativeCompile>().configureEach {
  compilerOptions.freeCompilerArgs.add(konanOsVersionMin)
}
tasks.withType<KotlinNativeLink>().configureEach {
  toolOptions.freeCompilerArgs.add(konanOsVersionMin)
}
