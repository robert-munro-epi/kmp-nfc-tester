rootProject.name = "kmp-nfc"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

include(
    ":core:emv",
    ":core:transport",
    ":core:trace",
    ":core:scenario",
    ":transport:pcsc",
    ":transport:android",
    ":designsystem",
    ":ui",
    ":app:desktop",
    ":app:android",
    ":camera:link",
    ":camera:app",
    ":app:camera-android",
)
