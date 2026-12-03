import com.mikepenz.aboutlibraries.plugin.DuplicateMode
import com.mikepenz.aboutlibraries.plugin.DuplicateRule

plugins {
    alias(libs.plugins.aboutlibraries.android)
    alias(libs.plugins.android.application)
    alias(libs.plugins.androidx.baselineprofile)
    alias(libs.plugins.detekt)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.google.services)
    alias(libs.plugins.kotlin.compose)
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
        compose = true
    }
    androidResources {
        // 只保留依赖库中与应用支持的语言相对应的翻译。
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
        // 同一项目拆出的多个构件（如 org.jetbrains.compose.*）按根坐标与名称合并为一条。
        duplicationMode = DuplicateMode.MERGE
        duplicationRule = DuplicateRule.SIMPLE
        mergePlatformArtifacts = true
    }
}

detekt {
    buildUponDefaultConfig = true
    parallel = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}

dependencies {
    implementation(project(":composeApp"))
    baselineProfile(project(":baselineprofile"))
    detektPlugins(libs.compose.rules.detekt)
    implementation(platform(libs.firebase.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.compose.foundation)
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.filekit.dialogs)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    implementation(libs.jetbrains.lifecycle.runtime.compose)
    implementation(libs.jetbrains.lifecycle.viewmodel)
    implementation(libs.kermit)
    implementation(libs.kermit.crashlytics)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.metrox.viewmodel)
    implementation(libs.metrox.viewmodel.compose)
}
