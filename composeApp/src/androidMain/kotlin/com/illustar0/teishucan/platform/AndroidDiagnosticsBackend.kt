package com.illustar0.teishucan.platform

import android.content.Context
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

@SingleIn(AppScope::class)
@Inject
class AndroidDiagnosticsBackend(private val context: Context) : DiagnosticsBackend {
    override fun setCollectionEnabled(isEnabled: Boolean) {
        FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(isEnabled)
        val crashlytics = FirebaseCrashlytics.getInstance()
        crashlytics.isCrashlyticsCollectionEnabled = isEnabled
        if (!isEnabled) crashlytics.deleteUnsentReports()
    }
}
