plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(libs.versions.java.get().toInt())
    // java.smartcardio is not in the default module graph for compilation.
    compilerOptions.freeCompilerArgs.add("-Xadd-modules=java.smartcardio")
}

dependencies {
    api(projects.core.transport)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

/** Hardware spike (03-transport.md section 3.4): `./gradlew :transport:pcsc:spike --console=plain`. */
tasks.register<JavaExec>("spike") {
    group = "verification"
    description = "Interactive PC/SC reader check with a phone or card"
    mainClass.set("com.epi.nfctester.transport.pcsc.SpikeKt")
    classpath = sourceSets["main"].runtimeClasspath
    standardInput = System.`in`
    providers.gradleProperty("reader").orNull?.let { args(it) }
    systemProperty("sun.security.smartcardio.t0GetResponse", "false")
    systemProperty("sun.security.smartcardio.t1GetResponse", "false")
}
