plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

val embedDictionaries by tasks.registering(EmbedTextFilesTask::class) {
    sources.from(fileTree("src/commonMain/data") { include("*.json") })
    packageName.set("com.epi.nfctester.emv.dictionary")
    objectName.set("EmbeddedDictionaryFiles")
    outputDir.set(layout.buildDirectory.dir("generated/embedded/commonMain/kotlin"))
}

kotlin {
    jvmToolchain(libs.versions.java.get().toInt())
    jvm("desktop")
    android {
        namespace = "com.epi.nfctester.emv"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
    }

    sourceSets {
        all { languageSettings.optIn("kotlin.time.ExperimentalTime") }
        commonMain {
            kotlin.srcDir(embedDictionaries)
            dependencies {
                implementation(libs.kotlinx.serialization.json)
                api(libs.kotlinx.datetime)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
