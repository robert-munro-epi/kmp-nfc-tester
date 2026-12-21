import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(libs.versions.java.get().toInt())
    compilerOptions {
        freeCompilerArgs.add("-Xadd-modules=java.smartcardio")
    }
}

dependencies {
    implementation(projects.ui)
    implementation(projects.transport.pcsc)
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
}

compose.desktop {
    application {
        mainClass = "com.epi.nfctester.desktop.MainKt"
        jvmArgs += listOf("--add-modules", "java.smartcardio", "--add-opens", "java.smartcardio/sun.security.smartcardio=ALL-UNNAMED")
        nativeDistributions {
            // Unsigned for now (08-roadmap.md): run from IntelliJ or `./gradlew :app:desktop:packageDmg`.
            targetFormats(TargetFormat.Dmg)
            packageName = "NFC Payment Tester"
            packageVersion = "1.0.0"
            modules("java.smartcardio", "java.prefs")
            macOS {
                bundleID = "com.epi.nfctester.desktop"
            }
        }
    }
}

// Run from a copy of the project's own classes, so rebuilding while the app is open cannot break it
// (the JVM loads classes lazily from jars that a build would replace). Keeps the last 5 copies.
tasks.withType<JavaExec>().matching { it.name == "run" }.configureEach {
    val snapshots = layout.buildDirectory.dir("run-snapshots")
    val projectRoot = rootDir
    val fileCollections = objects
    doFirst {
        val root = snapshots.get().asFile
        root.listFiles().orEmpty().sortedByDescending { it.name }.drop(4).forEach { it.deleteRecursively() }
        val dir = root.resolve(System.currentTimeMillis().toString())
        val copied = classpath.files.mapIndexed { i, f ->
            if (!f.exists() || !f.startsWith(projectRoot)) return@mapIndexed f
            val target = dir.resolve("$i-${f.name}")
            if (f.isDirectory) f.copyRecursively(target) else f.copyTo(target)
            target
        }
        classpath = fileCollections.fileCollection().from(copied)
    }
}
