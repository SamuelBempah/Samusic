import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val desktopVersion = "1.11.0"
val javafx = "21.0.5"

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17); freeCompilerArgs.add("-Xjdk-release=17") } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

dependencies {
    implementation(project(":shared"))
    implementation("net.java.dev.jna:jna-platform:5.14.0")
    // Native renderer per target (-PtargetOs=win|linux|mac|all) so each download stays under GitHub's 100 MB file limit.
    val target = (findProperty("targetOs") as String?) ?: "all"
    if (target == "win" || target == "all") runtimeOnly(compose.desktop.windows_x64)
    if (target == "linux" || target == "all") runtimeOnly(compose.desktop.linux_x64)
    if (target == "mac" || target == "all") { runtimeOnly(compose.desktop.macos_x64); runtimeOnly(compose.desktop.macos_arm64) }
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("io.coil-kt.coil3:coil-compose:3.0.4")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")

    // What the shared module compiles against but leaves to its applications.
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.26.3")

    // Audio and video playback: JavaFX Media, with every platform's natives bundled.
    val fxOs = when (target) { "win" -> listOf("win"); "linux" -> listOf("linux"); "mac" -> listOf("mac", "mac-aarch64"); else -> listOf("win", "linux", "mac", "mac-aarch64") }
    for (os in fxOs) {
        implementation("org.openjfx:javafx-base:$javafx:$os")
        implementation("org.openjfx:javafx-graphics:$javafx:$os")
        implementation("org.openjfx:javafx-media:$javafx:$os")
    }
}

compose.desktop {
    application {
        mainClass = "com.samusic.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "Samusic"
            packageVersion = desktopVersion
            description = "Samusic for PC"
            vendor = "Samusic"
            windows {
                menuGroup = "Samusic"
                shortcut = true
                dirChooser = true
                upgradeUuid = "7d3f6f6e-5a0b-4c83-9a46-3b1f2f8f8a11"
            }
            modules("java.sql", "java.naming", "jdk.unsupported", "java.net.http", "jdk.crypto.ec", "java.management")
        }
        buildTypes.release.proguard { isEnabled.set(false) }
    }
}
