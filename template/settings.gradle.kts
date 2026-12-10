pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven {
            url = uri(providers.gradleProperty("xcadeySdkRepository").getOrElse("../maven"))
            content { includeGroup("com.xcadey") }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "xcadey-extension"
