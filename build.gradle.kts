plugins {
    id("com.android.application") version "8.11.1" apply false
    id("com.android.library") version "8.11.1" apply false
}

allprojects {
    group = "com.xcadey"
    version = rootProject.providers.gradleProperty("xcadeySdkVersion").get()
}
