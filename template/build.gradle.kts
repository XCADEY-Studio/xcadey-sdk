plugins {
    id("com.android.application") version "8.11.1"
}

val sdkVersion = providers.gradleProperty("xcadeySdkVersion").get()

android {
    namespace = "com.xcadey.template"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.xcadey.template"
        minSdk = 27
        targetSdk = 36
        versionCode = 1
        versionName = sdkVersion
    }
}

dependencies {
    implementation("com.xcadey:xcadey-sdk:$sdkVersion")
}
