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
        google()
        mavenCentral()
    }
}
rootProject.name = "GigaSttApp"
include(":app")
// LLM: llama.cpp через JNI (app/src/main/cpp), отдельный Gradle-модуль не нужен.
