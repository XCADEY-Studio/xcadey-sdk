plugins {
    id("com.android.library")
    id("maven-publish")
}

android {
    namespace = "com.xcadey.sdk"
    compileSdk = 36

    defaultConfig {
        minSdk = 27
    }

    buildFeatures {
        aidl = true
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

publishing {
    repositories {
        maven {
            name = "developerBundle"
            url = layout.buildDirectory.dir("developer-maven").get().asFile.toURI()
        }
    }

    publications {
        register<MavenPublication>("release") {
            artifactId = "xcadey-sdk"
            afterEvaluate {
                from(components["release"])
            }
        }
    }
}
