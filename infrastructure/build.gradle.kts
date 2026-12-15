plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "com.hungnh06tlu.finpilot.infrastructure"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    minSdk = 24
    consumerProguardFiles("consumer-rules.pro")
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  implementation(project(":application"))
  implementation(project(":domain"))
  testImplementation(libs.junit)
}
