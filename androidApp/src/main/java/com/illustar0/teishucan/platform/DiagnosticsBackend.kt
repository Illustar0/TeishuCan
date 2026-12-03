package com.illustar0.teishucan.platform

import android.content.Context
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/** 接收用户诊断上报开关变化的平台遥测与崩溃收集后端。 */
interface DiagnosticsBackend {
    val isSupported: Boolean

    fun setCollectionEnabled(isEnabled: Boolean)
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class AndroidDiagnosticsBackend(private val context: Context) : DiagnosticsBackend {
    override val isSupported: Boolean = true

    override fun setCollectionEnabled(isEnabled: Boolean) {
        FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(isEnabled)
        val crashlytics = FirebaseCrashlytics.getInstance()
        crashlytics.isCrashlyticsCollectionEnabled = isEnabled
        if (!isEnabled) crashlytics.deleteUnsentReports()
    }
}
