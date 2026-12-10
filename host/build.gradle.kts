plugins {
    id("com.android.library")
}

android {
    namespace = "com.xcadey.sdk.host"
    compileSdk = 36

    defaultConfig {
        minSdk = 27
    }
}

dependencies {
    api(project(":sdk"))
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
