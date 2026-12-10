plugins {
    id("com.android.application")
}

android {
    namespace = "com.xcadey.sdk.development"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.xcadey.sdk.development"
        minSdk = 27
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    implementation(project(":host"))
}
