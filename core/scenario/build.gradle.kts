plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

val embedScenarios by tasks.registering(EmbedTextFilesTask::class) {
    sources.from(fileTree(rootProject.layout.projectDirectory.dir("scenarios")) { include("*.json") })
    packageName.set("com.epi.nfctester.scenario")
    objectName.set("EmbeddedScenarioFiles")
    outputDir.set(layout.buildDirectory.dir("generated/embedded/commonMain/kotlin"))
}

kotlin {
    jvmToolchain(libs.versions.java.get().toInt())
    jvm("desktop")
    android {
        namespace = "com.epi.nfctester.scenario"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
    }

    sourceSets {
        all {
            languageSettings.optIn("kotlinx.serialization.ExperimentalSerializationApi")
            languageSettings.optIn("kotlin.time.ExperimentalTime")
        }
        commonMain {
            kotlin.srcDir(embedScenarios)
            dependencies {
                api(projects.core.emv)
                api(projects.core.transport)
                api(projects.core.trace)
                api(libs.kotlinx.serialization.json)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
