plugins {
    alias(libs.plugins.android.library)
}
android {
    namespace = "com.kern.ime"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // The development dictionaries live in spec/dictionary (one copy for both platforms). Replace before release.
    sourceSets.getByName("main").assets.srcDir("../../spec/dictionary")
}
dependencies {
    implementation(project(":core"))
}
