import java.util.Properties
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val signing = Properties().apply { load(rootProject.file(".signing/release.properties").inputStream()) }
android {
    namespace = "com.photomark.app"
    compileSdk = 34
    defaultConfig { applicationId = "com.photomark.app"; minSdk = 29; targetSdk = 34; versionCode = 1; versionName = "1.0"; testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    signingConfigs { create("release") { storeFile = rootProject.file(".signing/photomark-release.jks"); storePassword = signing.getProperty("storePassword"); keyAlias = "photomark"; keyPassword = signing.getProperty("keyPassword") } }
    buildTypes { getByName("release") { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("release") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true }
}
dependencies { implementation("androidx.core:core:1.13.1"); testImplementation("junit:junit:4.13.2"); androidTestImplementation("androidx.test:runner:1.5.2"); androidTestImplementation("androidx.test.ext:junit:1.1.5") }
