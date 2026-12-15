import dev.nucleusframework.desktop.application.dsl.TargetFormat
import dev.nucleusframework.desktop.application.tasks.AbstractElectronBuilderPackageTask
import dev.nucleusframework.desktop.application.tasks.AbstractJPackageTask
import dev.nucleusframework.desktop.application.tasks.AbstractMergeUpdateYmlTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.nucleus)
    alias(libs.plugins.sentry.jvm)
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
val sentryAuthToken = providers.environmentVariable("SENTRY_AUTH_TOKEN")
val shouldUploadSentrySourceContext = sentryAuthToken.map(String::isNotBlank).getOrElse(false)

sentry {
    org.set("miafak")
    projectName.set("teishucan-desktop")
    authToken.set(sentryAuthToken)
    includeSourceContext.set(shouldUploadSentrySourceContext)
    additionalSourceDirsForSourceContext.set(
        listOf(
            "../composeApp/src/commonMain/kotlin",
            "../composeApp/src/jvmMain/kotlin",
            "../composeApp/src/jvmAndAndroidMain/kotlin",
        ),
    )
    // 依赖版本由 libs.versions.toml 统一管理，避免插件隐式添加额外集成。
    autoInstallation {
        enabled.set(false)
    }
    includeDependenciesReport.set(false)
}

// Sentry 插件将 build/generated/sentry 加入 main 资源目录，Nucleus 扫描资源目录时未声明对其生成任务的依赖。
tasks.matching { it.name == "generateGraalvmProjectResourceMetadata" }.configureEach {
    dependsOn(tasks.matching { it.name == "generateSentryDebugMetaPropertiesjava" })
}

if (shouldUploadSentrySourceContext) {
    // 源码包复用本次构建写入二进制的 bundle ID，待 GraalVM 打包成功后再上传。
    tasks.matching { it.name == "sentryUploadSourceBundleJava" }.configureEach {
        mustRunAfter("packageGraalvmDmg", "packageGraalvmZip")
    }
}

nucleus.application {
    mainClass = "com.illustar0.teishucan.MainKt"

    buildTypes.release.proguard {
        // ProGuard 不像 R8 那样自己读库里带的规则；打开后还会保留各库经 ServiceLoader 加载的实现。
        consumerRules = true
        configurationFiles.from(project.file("proguard-rules.pro"))
    }

    graalvm {
        isEnabled = true
        imageName = "TeishuCan"
        // 固定工具链版本，避免每次构建都请求 GitHub Releases API 解析最新创新版，也能稳定复用缓存。
        toolchain {
            version = "25i6"
        }
        // Native Image 默认只打包构建机当前 Locale；中文自然排序、日期格式与应用内语言切换依赖中英文数据。
        buildArgs.add("-H:IncludeLocales=en,zh")
    }

    nativeDistributions {
        targetFormats(TargetFormat.Dmg, TargetFormat.Zip)
        packageName = "TeishuCan"
        packageVersion = projectVersion.versionCore
        // 让 electron-builder 直接按发布命名产出产物，保证 latest-mac.yml 与 .blockmap 里的文件名一致。
        artifactName = "TeishuCan-${projectVersion.versionName}-macos-\${arch}.\${ext}"
        // 清理依赖 JAR 中非当前系统与架构的原生库（如其他平台的 libzzu、JNA），避免被打入原生镜像堆。
        cleanupNativeLibs = true
        protocol("TeishuCan", "teishucan")

        macOS {
            bundleID = "com.illustar0.teishucan"
            // 由 iosApp 的 AppIcon.png 按 macOS 图标网格生成：824px 圆角主体居中放在 1024px 画布上。
            iconFile = project.file("packaging/macos/TeishuCan.icns")
            infoPlist {
                extraKeysRawXml = """
                    <key>LSHasLocalizedDisplayName</key>
                    <true/>
                """.trimIndent()
                localization(
                    "en",
                    mapOf(
                        "CFBundleDisplayName" to "TeishuCan",
                        "CFBundleName" to "TeishuCan",
                    ),
                )
                localization(
                    "zh-Hans",
                    mapOf(
                        "CFBundleDisplayName" to "再见郑大",
                        "CFBundleName" to "再见郑大",
                    ),
                )
            }
        }
    }
}

// 课表小组件复用 iOS 的 SwiftUI 源码，编成 WidgetKit 扩展放进 .app 的 PlugIns；只有 macOS 上能编。
if (System.getProperty("os.name").startsWith("Mac")) {
    val widgetSources = rootProject.layout.projectDirectory.dir("iosApp/ClassWidgetsExtension")
    val widgetPackaging = layout.projectDirectory.dir("packaging/macos/widgets")
    val widgetOutput = layout.buildDirectory.dir("macos-widgets")
    val buildMacWidgets = tasks.register<Exec>("buildMacWidgets") {
        description = "Compiles the class widgets into a macOS WidgetKit extension."
        inputs.dir(widgetSources)
        inputs.dir(widgetPackaging)
        inputs.property("version", projectVersion.versionCore)
        outputs.dir(widgetOutput)
        commandLine(
            widgetPackaging.file("build.sh").asFile,
            widgetSources.asFile,
            widgetOutput.get().asFile,
            projectVersion.versionCore,
        )
    }
    // Nucleus 只收现成的 .appex 文件，不知道它由哪个任务产出。
    tasks.withType<AbstractJPackageTask>().configureEach { dependsOn(buildMacWidgets) }
    tasks.withType<AbstractElectronBuilderPackageTask>().configureEach { dependsOn(buildMacWidgets) }
    tasks.matching { it.name == "embedGraalvmAppExtensions" }.configureEach { dependsOn(buildMacWidgets) }

    nucleus.application.nativeDistributions.macOS {
        appExtensions {
            extension("ClassWidgets") {
                appex(widgetOutput.get().file("ClassWidgets.appex").asFile)
                // 沙盒里的扩展只能读到桌面版写快照的那个目录。
                entitlements(widgetPackaging.file("ClassWidgets.entitlements").asFile)
            }
        }
    }

    val graalvmPackageTasks = tasks.withType<AbstractElectronBuilderPackageTask>().matching {
        it.name == "packageGraalvmDmg" || it.name == "packageGraalvmZip"
    }
    tasks.register<AbstractMergeUpdateYmlTask>("mergeGraalvmUpdateYml") {
        description = "Merges DMG and ZIP auto-update manifests into a single latest-mac.yml."
        dependsOn(graalvmPackageTasks)
        perFormatOutputDirs.from(
            layout.buildDirectory.dir("compose/binaries/main/graalvm-dmg"),
            layout.buildDirectory.dir("compose/binaries/main/graalvm-zip"),
        )
        destinationDir.set(layout.buildDirectory.dir("compose/binaries/main/graalvm-update-yml"))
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
