plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose"); id("com.google.devtools.ksp") }
android {
  namespace = "com.studynest.app"; compileSdk = 35
  defaultConfig { applicationId = "com.studynest.app"; minSdk = 29; targetSdk = 35; versionCode = 1; versionName = "0.1" }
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
  implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0-beta1") // camera document scanner
}
