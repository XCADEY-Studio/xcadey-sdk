plugins {
    id("com.android.application")
}

android {
    namespace = "com.xcadey.sdk.dashboard"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.xcadey.sdk.dashboard"
        minSdk = 27
        targetSdk = 36
        versionCode = 5
        versionName = "0.5.0"
    }
}

dependencies {
    val sdkProject = findProject(":sdk")
    if (sdkProject != null) {
        implementation(sdkProject)
    } else {
        implementation("com.xcadey:xcadey-sdk:${providers.gradleProperty("xcadeySdkVersion").get()}")
    }
}
