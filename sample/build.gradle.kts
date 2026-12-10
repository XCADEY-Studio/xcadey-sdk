plugins {
    id("com.android.application")
}

android {
    namespace = "com.xcadey.sdk.sample"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.xcadey.sdk.sample"
        minSdk = 27
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        buildConfig = true
    }

    flavorDimensions += "host"
    productFlavors {
        create("alpha800") {
            dimension = "host"
            manifestPlaceholders["hostPackage"] = "com.xcadey.bike_computer"
            buildConfigField("String", "HOST_PACKAGE", "\"com.xcadey.bike_computer\"")
        }
        create("development") {
            dimension = "host"
            applicationIdSuffix = ".development"
            manifestPlaceholders["hostPackage"] = "com.xcadey.sdk.development"
            buildConfigField("String", "HOST_PACKAGE", "\"com.xcadey.sdk.development\"")
        }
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
