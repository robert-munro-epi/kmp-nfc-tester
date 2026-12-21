// The Wero design system, built from the copy in upstream/ (tools/sync-design-system.sh replaces it).
// Only desktop and Android are built here; upstream's own build file is kept as upstream.build.gradle.kts.txt.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
}

val upstream = "upstream/src"

kotlin {
    jvmToolchain(libs.versions.java.get().toInt())
    jvm("desktop")
    android {
        namespace = "com.agenticds.designsystem"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        androidResources.enable = true
    }

    sourceSets {
        commonMain {
            kotlin.srcDir("$upstream/commonMain/kotlin")
            dependencies {
                api(compose.runtime)
                api(compose.foundation)
                api(compose.material3)
                api(compose.ui)
                api(compose.components.resources)
            }
        }
        named("desktopMain") { kotlin.srcDir("$upstream/desktopMain/kotlin") }
        androidMain {
            kotlin.srcDir("$upstream/androidMain/kotlin")
            dependencies { implementation(compose.components.uiToolingPreview) }
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.agenticds.designsystem.generated.resources"
    generateResClass = always
    customDirectory("commonMain", provider { layout.projectDirectory.dir("$upstream/commonMain/composeResources") })
}
