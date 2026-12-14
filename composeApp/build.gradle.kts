import com.mikepenz.aboutlibraries.plugin.AboutLibrariesTask
import com.mikepenz.aboutlibraries.plugin.DuplicateMode
import com.mikepenz.aboutlibraries.plugin.DuplicateRule
import dev.detekt.gradle.Detekt
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.metro)
    alias(libs.plugins.detekt)
    alias(libs.plugins.aboutlibraries)
}

val projectVersion = computeProjectVersion()

val appBuildInfoKotlinDir = layout.buildDirectory.dir("generated/appBuildInfo/commonMain/kotlin")

val generateAppBuildInfo = tasks.register("generateAppBuildInfo") {
    val versionName = projectVersion.versionName
    val versionCode = projectVersion.versionCode
    val versionCore = projectVersion.versionCore
    // 只有 CI 打包分发的构建会设置该变量；本地构建一律不上报诊断数据，以免开发数据混进正式版统计。
    val isOfficialBuild = providers.environmentVariable("TEISHUCAN_OFFICIAL_BUILD")
        .map { it == "true" }
        .getOrElse(false)
    // doLast 不能引用脚本顶层的变量，否则配置缓存无法序列化，先存成局部变量。
    val kotlinDir = appBuildInfoKotlinDir
    // 供 Gradle 外部流程读取版本号（iosApp 构建脚本写入 Info.plist、CI 命名 IPA）。
    val versionPropertiesFile = layout.buildDirectory.file("generated/appBuildInfo/version.properties")
    inputs.property("versionName", versionName)
    inputs.property("versionCode", versionCode)
    inputs.property("isOfficialBuild", isOfficialBuild)
    outputs.dir(kotlinDir)
    outputs.file(versionPropertiesFile)
    doLast {
        // versionCore 供 Apple 的 CFBundleShortVersionString 使用，它只允许数字和点。
        versionPropertiesFile.get().asFile.writeText(
            """
            versionName=$versionName
            versionCode=$versionCode
            versionCore=$versionCore
            """.trimIndent() + "\n",
        )

        val pkgDir = kotlinDir.get().dir("com/illustar0/teishucan/platform").asFile
        pkgDir.mkdirs()
        val escapedName = versionName.replace("\\", "\\\\").replace("\"", "\\\"")
        pkgDir.resolve("GeneratedAppBuildInfo.kt").writeText(
            """
            package com.illustar0.teishucan.platform

            internal object GeneratedAppBuildInfo {
                const val VERSION_NAME: String = "$escapedName"
                const val VERSION_CODE: Int = $versionCode
                const val IS_OFFICIAL_BUILD: Boolean = $isOfficialBuild
            }
            """.trimIndent() + "\n",
        )
    }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    // 在默认层级上加一个源码集，存放 Android 和 JVM 共用、只依赖 java.* 的实现。
    // withAndroidTarget() 认不出 Android KMP 库插件创建的目标，改按平台类型匹配。
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jvmAndAndroid") {
                withJvm()
                withCompilations { it.platformType == KotlinPlatformType.androidJvm }
            }
        }
    }

    android {
        namespace = "com.illustar0.teishucan.shared"
        compileSdk {
            version = release(37) {
                minorApiLevel = 2
            }
        }
        minSdk = 29

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }

        androidResources {
            enable = true
        }

        withHostTestBuilder {}
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "ComposeApp"
            binaryOption("bundleId", "com.illustar0.teishucan.ComposeApp")
            // SwiftPM 导入的 Firebase 与 CrashKiOS 都要求静态链接，由 App 在最终链接时提供原生库。
            isStatic = true
        }
    }

    jvm {
        compilerOptions {
            // 桌面端通过 FFM 调用系统框架，FFM 从 JDK 22 起才是正式 API；打包带的运行时是 JDK 25。
            jvmTarget.set(JvmTarget.JVM_25)
        }
        // 和 Nucleus 给应用加的启动参数一致，允许 FFM 调用原生函数。
        testRuns.named("test") {
            executionTask.configure { jvmArgs("--enable-native-access=ALL-UNNAMED") }
        }
    }

    // Kotlin 直接调用 Firebase 的 Objective-C API；同一份 Swift 包经生成的中间包链接进 iosApp，两边版本一致。
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    swiftPMDependencies {
        iosMinimumDeploymentTarget.set("16.0")
        swiftPackage(
            url = url("https://github.com/firebase/firebase-ios-sdk.git"),
            version = from(libs.versions.firebaseIos.get()),
            products = listOf(product("FirebaseAnalytics"), product("FirebaseCrashlytics")),
        )
    }

    sourceSets {
        commonMain {
            // 只把 Kotlin 目录加入源码，version.properties 不属于源码；map 保留对生成任务的依赖。
            kotlin.srcDir(generateAppBuildInfo.map { appBuildInfoKotlinDir.get() })
            dependencies {
                implementation(libs.aboutlibraries.core)
                implementation(libs.compose.components.resources)
                implementation(libs.compose.foundation)
                implementation(libs.compose.runtime)
                implementation(libs.compose.ui)
                implementation(libs.compose.ui.graphics)
                implementation(libs.compose.ui.tooling.preview)
                implementation(libs.filekit.core)
                implementation(libs.filekit.dialogs)
                implementation(libs.jetbrains.lifecycle.runtime.compose)
                implementation(libs.jetbrains.lifecycle.viewmodel)
                implementation(libs.jetbrains.lifecycle.viewmodel.compose)
                implementation(libs.jetbrains.lifecycle.viewmodel.savedstate)
                implementation(libs.jetbrains.navigationevent.compose)
                implementation(libs.kermit)
                implementation(libs.kermit.io)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.datetime)
                implementation(libs.kotlinx.serialization.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.ktor.client.core)
                implementation(libs.markdown)
                implementation(libs.metrox.viewmodel)
                implementation(libs.metrox.viewmodel.compose)
                implementation(libs.miuix.blur)
                implementation(libs.miuix.glass)
                implementation(libs.miuix.icons.symbol)
                implementation(libs.miuix.nav)
                implementation(libs.miuix.preference)
                implementation(libs.miuix.ui)
                implementation(libs.okio)
                implementation(libs.semver)
                implementation(libs.zzu)
                implementation(libs.androidx.datastore)
                implementation(libs.androidx.datastore.core.okio)
            }
        }

        androidMain.dependencies {
            implementation(project.dependencies.platform(libs.firebase.bom))
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.appcompat)
            implementation(libs.androidx.browser)
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.credentials)
            // 小组件接收器继承自 Glance，应用模块的 Manifest 声明它们时要能认出父类。
            api(libs.androidx.glance.appwidget)
            implementation(libs.compose.ui.tooling)
            implementation(libs.firebase.analytics)
            implementation(libs.firebase.crashlytics)
            implementation(libs.ktor.client.android)
            implementation(libs.tink.android)
        }

        iosMain.dependencies {
            implementation(libs.kermit.crashlytics)
            implementation(libs.ktor.client.darwin)
        }

        jvmMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.nucleus.application)
            implementation(libs.nucleus.native.http)
            implementation(libs.nucleus.native.http.okhttp)
            implementation(libs.nucleus.native.proxy)
            implementation(libs.nucleus.notification.macos)
            implementation(libs.nucleus.share)
            implementation(libs.nucleus.updater.runtime)
            implementation(libs.nucleus.widget.macos)
            implementation(libs.sentry)
        }

        // iOS 适配器广泛调用 Apple 系统框架与 C/Objective-C 互操作 API，统一启用 opt-in；下属源集须与 iosMain 保持一致。
        matching { it.name.startsWith("ios") }.configureEach {
            languageSettings.optIn("kotlinx.cinterop.ExperimentalForeignApi")
            languageSettings.optIn("kotlinx.cinterop.BetaInteropApi")
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.okio.fakefilesystem)
        }
    }
}

// 为 iosMain 和 jvmMain 生成 files/aboutlibraries.json 并打入 Compose 资源；Android 端许可证清单在拥有完整依赖图的 :androidApp 中生成。
val iosLicensesDir = layout.buildDirectory.dir("generated/aboutLibraries/ios")
val jvmLicensesDir = layout.buildDirectory.dir("generated/aboutLibraries/jvm")

// AboutLibraries 仅扫描 *CompileClasspath 配置，无法识别 Kotlin/Native 的 klib 配置；
// 取涵盖双端 iOS 公共依赖的 metadataIosMainCompileClasspath（变体名为去掉后缀的 metadataIosMain）。
val iosLicensesVariant = "metadataIosMain"

// JVM 目标的依赖就在 jvmCompileClasspath 里，按默认的 jvm 变体收集即可。
val jvmLicensesVariant = "jvm"

aboutLibraries {
    library {
        // 与 :androidApp 一致：同一项目拆出的多个构件按根坐标与名称合并为一条。
        duplicationMode = DuplicateMode.MERGE
        duplicationRule = DuplicateRule.SIMPLE
        mergePlatformArtifacts = true
    }
    collect {
        filterVariants.addAll(iosLicensesVariant, jvmLicensesVariant)
    }
    exports {
        create(iosLicensesVariant) {
            outputFile = iosLicensesDir.map { it.file("files/aboutlibraries.json") }
        }
        create(jvmLicensesVariant) {
            outputFile = jvmLicensesDir.map { it.file("files/aboutlibraries.json") }
        }
    }
}

// 插件按目标名注册导出任务（默认变体 iosArm64 无收集结果），改绑为 metadataIosMain 以导出上述依赖。
val exportIosLicenses = tasks.named<AboutLibrariesTask>("exportLibraryDefinitionsIosArm64") {
    variant.set(iosLicensesVariant)
}

val exportJvmLicenses = tasks.named<AboutLibrariesTask>("exportLibraryDefinitionsJvm")

compose.resources {
    packageOfResClass = "com.illustar0.teishucan.resources"
    generateResClass = always
    customDirectory(
        sourceSetName = "iosMain",
        directoryProvider = exportIosLicenses.map { iosLicensesDir.get() },
    )
    customDirectory(
        sourceSetName = "jvmMain",
        directoryProvider = exportJvmLicenses.map { jvmLicensesDir.get() },
    )
}

detekt {
    buildUponDefaultConfig = true
    parallel = true
    source.setFrom(
        "src/commonMain/kotlin",
        "src/androidMain/kotlin",
        "src/jvmAndAndroidMain/kotlin",
        "src/iosMain/kotlin",
        "src/jvmMain/kotlin",
        "src/commonTest/kotlin",
        "src/androidHostTest/kotlin",
        "src/jvmTest/kotlin",
    )
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}

tasks.withType<Detekt>().configureEach {
    // 改编自 Miuix 示例与 InstallerX-Revived，保持与上游接近以便同步，不按本项目的规则检查。
    exclude(
        "**/ui/component/animation/**",
        "**/ui/component/effect/**",
        "**/ui/component/liquid/**",
        "**/ui/component/predictiveback/**",
        "**/build/**",
    )
}

dependencies {
    detektPlugins(libs.compose.rules.detekt)
}
