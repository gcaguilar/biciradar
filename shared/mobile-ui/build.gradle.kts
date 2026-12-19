import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.android.kotlin.multiplatform.library)
  alias(libs.plugins.compose.multiplatform)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.metro)
}

compose.resources {
  publicResClass = true
  packageOfResClass = "com.gcaguilar.biciradar.mobile_ui.generated.resources"
  generateResClass = always
}

composeCompiler {
  stabilityConfigurationFiles.add(layout.projectDirectory.file("compose_stability.conf"))
}

if (providers.gradleProperty("composeReports").orNull == "true") {
  composeCompiler {
    reportsDestination = layout.buildDirectory.dir("compose_compiler")
    metricsDestination = layout.buildDirectory.dir("compose_compiler")
  }
}

kotlin {
  android {
    compileSdk {
      version = release(37) { minorApiLevel = 1 }
    }
    minSdk = 26
    namespace = "com.gcaguilar.biciradar.shared.mobileui"
    compilerOptions {
      jvmTarget.set(JvmTarget.JVM_17)
    }
    androidResources {
      enable = true
    }
    withHostTest {}
  }
  jvm {
    compilerOptions {
      jvmTarget.set(JvmTarget.JVM_17)
    }
  }
  iosArm64()
  iosSimulatorArm64()

  applyDefaultHierarchyTemplate()

  sourceSets {
    commonMain.dependencies {
      api(project(":shared:core"))
      implementation(compose.foundation)
      implementation(compose.materialIconsExtended)
      implementation(libs.jetbrains.compose.material3)
      implementation(compose.runtime)
      implementation(compose.ui)
      implementation(libs.jetbrains.compose.material3.adaptive)
      implementation(libs.jetbrains.compose.material3.adaptive.layout)
      implementation(libs.jetbrains.compose.material3.adaptive.navigation)
      implementation(libs.compose.resources)
      implementation(libs.metro.runtime)
      implementation(libs.metrox.viewmodel)
      implementation(libs.metrox.viewmodel.compose)
      implementation(libs.androidx.lifecycle.runtime.compose)
      implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
      implementation(libs.navigation.compose)
    }
    commonTest.dependencies {
      implementation(libs.coroutines.test)
      implementation(libs.kotlin.test)
      implementation(project(":shared:test-utils"))
      implementation(libs.turbine)
    }
    androidMain.dependencies {
      implementation(libs.androidx.activity.compose)
    }
  }
}
