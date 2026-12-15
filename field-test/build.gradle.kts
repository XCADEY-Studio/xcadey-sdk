plugins {
    id("com.android.application")
}

android {
    namespace = "com.xcadey.sdk.fieldtest"
    compileSdk = 36

    sourceSets.getByName("main").assets.srcDir(rootProject.file("sample/src/alpha800/assets"))

    defaultConfig {
        applicationId = "com.xcadey.sdk.fieldtest"
        minSdk = 27
        targetSdk = 36
        versionCode = 2
        versionName = "0.1.1"
    }
}

dependencies {
    implementation(project(":sdk"))
}
