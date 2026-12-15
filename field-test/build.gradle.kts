plugins {
    id("com.android.application")
}

android {
    namespace = "com.xcadey.sdk.fieldtest"
    compileSdk = 36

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
