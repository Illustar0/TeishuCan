import dev.nucleusframework.desktop.application.dsl.TargetFormat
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
    targetCompatibility = JavaVersion.VERSION_25
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_25)
    }
}

val projectVersion = computeProjectVersion()

nucleus.application {
    mainClass = "com.illustar0.teishucan.MainKt"

    nativeDistributions {
        targetFormats(TargetFormat.Dmg)
        packageName = "TeishuCan"
        packageVersion = projectVersion.versionCore
        protocol("TeishuCan", "teishucan")

        macOS {
            bundleID = "com.illustar0.teishucan"
            // 由 iosApp 的 AppIcon.png 按 macOS 图标网格生成：824px 圆角主体居中放在 1024px 画布上。
            iconFile = project.file("packaging/macos/TeishuCan.icns")
        }
    }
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
