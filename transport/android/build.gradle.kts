plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The reader mode logic is plain Kotlin in commonMain (tested on the JVM); androidMain wraps NfcAdapter and IsoDep.
kotlin {
    jvmToolchain(libs.versions.java.get().toInt())
    jvm("desktop")
    android {
        namespace = "com.epi.nfctester.transport.android"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.core.transport)
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
