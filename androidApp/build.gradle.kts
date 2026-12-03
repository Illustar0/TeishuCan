import com.mikepenz.aboutlibraries.plugin.DuplicateRule
import dev.detekt.gradle.Detekt

plugins {
    alias(libs.plugins.aboutlibraries.android)
    alias(libs.plugins.android.application)
    alias(libs.plugins.androidx.baselineprofile)
    alias(libs.plugins.detekt)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.google.services)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.metro)
}

val projectVersion = computeProjectVersion()

android {
    namespace = "com.illustar0.teishucan"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.illustar0.teishucan"
        minSdk = 29
        targetSdk = 37
        versionCode = projectVersion.versionCode
        versionName = projectVersion.versionName
    }

    buildTypes {
        release {
            // Baseline Profile 插件只认这对旧开关，要靠它们派生出不混淆的 nonMinifiedRelease，
            // 所以这里不用 optimization {} DSL。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")

            // 签名用的环境变量只由 Release workflow 提供；本地没有时 release 包保持未签名。
            val keystoreFile = providers.environmentVariable("RELEASE_KEYSTORE_FILE")
            if (keystoreFile.isPresent) {
                signingConfig = signingConfigs.create("release") {
                    storeFile = file(keystoreFile.get())
                    storePassword = providers.environmentVariable("RELEASE_KEYSTORE_PASSWORD").get()
                    keyAlias = providers.environmentVariable("RELEASE_KEY_ALIAS").get()
                    keyPassword = providers.environmentVariable("RELEASE_KEY_PASSWORD").get()
                }
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    androidResources {
        generateLocaleConfig = true
        // 默认 values 是日语，只保留依赖库中与之对应的日语和中文翻译。
        localeFilters += listOf("ja", "zh")
    }
    // 不上架 Google Play，不需要只有 Play 能解密的依赖清单。
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    packaging {
        jniLibs {
            // JNA 自带 armeabi、mips 和 mips64 的库，但 minSdk 29 的设备不会是这些架构。
            excludes += listOf("lib/armeabi/**", "lib/mips/**", "lib/mips64/**")
        }
    }
    // 原生库占了 APK 的大头，按 ABI 拆分后每个包只带一种架构，universal 包留给不清楚自己架构的用户。
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
            isUniversalApk = true
        }
    }
}

aboutLibraries {
    library {
        // 同一项目拆出的多个构件（如 androidx.compose.*）按 groupId 与名称合并为一条。
        duplicationRule = DuplicateRule.SIMPLE
    }
}

detekt {
    buildUponDefaultConfig = true
    parallel = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}

tasks.withType<Detekt>().configureEach {
    // 改编自 Miuix 示例与 InstallerX-Revived，保持与上游接近以便同步，不按本项目的规则检查。
    exclude(
        "**/ui/component/animation/**",
        "**/ui/component/effect/**",
        "**/ui/component/liquid/**",
        "**/ui/component/predictiveback/**",
    )
}

dependencies {
    baselineProfile(project(":baselineprofile"))
    detektPlugins(libs.compose.rules.detekt)
    implementation(libs.aboutlibraries.core)
    implementation(libs.kermit)
    implementation(libs.kermit.crashlytics)
    implementation(libs.kermit.io)
    implementation(libs.zzu)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.datetime)
    implementation(platform(libs.androidx.compose.bom))
    implementation(platform(libs.firebase.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.datastore.core.okio)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.filekit.core)
    implementation(libs.filekit.dialogs)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.ktor.client.android)
    implementation(libs.ktor.client.core)
    implementation(libs.markdown)
    implementation(libs.metrox.viewmodel)
    implementation(libs.metrox.viewmodel.compose)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.icons)
    implementation(libs.miuix.nav)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.ui)
    implementation(libs.okio)
    implementation(libs.semver)
    implementation(libs.tink.android)
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.okio.fakefilesystem)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
