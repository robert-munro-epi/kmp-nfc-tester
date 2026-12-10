import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(libs.versions.java.get().toInt())
}

dependencies {
    implementation(projects.ui)
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
}

compose.desktop {
    application {
        mainClass = "com.epi.nfctester.desktop.MainKt"
        nativeDistributions {
            // Unsigned for now (08-roadmap.md): run from IntelliJ or `./gradlew :app:desktop:packageDmg`.
            targetFormats(TargetFormat.Dmg)
            packageName = "NFC Payment Tester"
            packageVersion = "1.0.0"
            modules("java.smartcardio")
            macOS {
                bundleID = "com.epi.nfctester.desktop"
            }
        }
    }
}
