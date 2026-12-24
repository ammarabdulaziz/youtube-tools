import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose)
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.coroutines.swing)
    testImplementation(kotlin("test"))
}

tasks.test {
    systemProperty("live", providers.gradleProperty("live").getOrElse(""))
    testLogging.showStandardStreams = true
}

compose.desktop.application {
    mainClass = "app.yttools.desktop.MainKt"
    jvmArgs += listOf("-Xmx512m", "-Dapple.awt.application.appearance=NSAppearanceNameAqua")
    nativeDistributions {
        targetFormats(TargetFormat.Dmg)
        packageName = "YouTube Tools"
        packageVersion = "1.0.0"
        modules("jdk.unsupported", "jdk.crypto.ec", "java.instrument")
        macOS {
            bundleID = "app.yttools.desktop"
            iconFile.set(project.file("icon.icns"))
        }
    }
}
