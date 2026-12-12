plugins {
    alias(libs.plugins.android.application)
}
android {
    namespace = "com.kern.app"
    compileSdk = 37
    defaultConfig {
        // PLACEHOLDER. An applicationId is permanent once published. Decide before the first Play upload.
        applicationId = "com.kern.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation(project(":core"))
    implementation(project(":ime"))
}
