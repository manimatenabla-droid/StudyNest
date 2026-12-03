plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose"); id("com.google.devtools.ksp") }
android {
  namespace = "com.studynest.app"; compileSdk = 35
  defaultConfig {
    applicationId = "com.studynest.app"; minSdk = 29; targetSdk = 35; versionCode = 1; versionName = "0.1"
    ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") } // keeps the OpenCV native code to phone processors only
  }
  buildFeatures { compose = true }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { jvmToolchain(17) }
dependencies {
  implementation(platform("androidx.compose:compose-bom:2024.09.00"))
  implementation("androidx.compose.material3:material3"); implementation("androidx.compose.material:material-icons-extended")
  implementation("androidx.compose.ui:ui"); implementation("androidx.activity:activity-compose:1.9.2")
  implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
  implementation("androidx.room:room-ktx:2.6.1"); ksp("androidx.room:room-compiler:2.6.1")
  implementation("io.coil-kt:coil-compose:2.7.0")
  implementation("com.tom-roush:pdfbox-android:2.0.27.0") // PDF text -> search index
  // Offline scanner: in-app camera (CameraX) and on-device page detection (OpenCV). No internet or Google services needed.
  implementation("androidx.camera:camera-core:1.3.4")
  implementation("androidx.camera:camera-camera2:1.3.4")
  implementation("androidx.camera:camera-lifecycle:1.3.4")
  implementation("androidx.camera:camera-view:1.3.4")
  implementation("org.opencv:opencv:4.9.0")
}
