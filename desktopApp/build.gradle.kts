import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.nucleus)
}

// 与 composeApp 的 jvm 目标保持同一字节码版本。
java {
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

nucleus.application {
    mainClass = "com.illustar0.teishucan.MainKt"
}

detekt {
    buildUponDefaultConfig = true
    parallel = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}

dependencies {
    detektPlugins(libs.compose.rules.detekt)
    implementation(project(":composeApp"))
    // 只带当前系统和架构的 Skiko 原生库。
    implementation(compose.desktop.currentOs)
}
