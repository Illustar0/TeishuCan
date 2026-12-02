package com.illustar0.teishucan

import android.app.Application
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import co.touchlab.kermit.ExperimentalKermitApi
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import co.touchlab.kermit.crashlytics.CrashlyticsLogWriter
import com.illustar0.teishucan.data.AppLogRepository
import com.illustar0.teishucan.data.AppUpdateRepository
import com.illustar0.teishucan.data.CampusRefresher
import com.illustar0.teishucan.data.DiagnosticsController
import com.illustar0.teishucan.data.FileLogWriter
import com.illustar0.teishucan.reminder.ClassReminders
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.flow.map

@HiltAndroidApp
class TeishuCanApplication : Application() {
    @Inject
    lateinit var appLogs: AppLogRepository

    @Inject
    lateinit var refresher: CampusRefresher

    @Inject
    lateinit var classReminders: ClassReminders

    @Inject
    lateinit var diagnostics: DiagnosticsController

    @Inject
    lateinit var updates: AppUpdateRepository

    @OptIn(ExperimentalKermitApi::class)
    override fun onCreate() {
        val fileLogWriter = FileLogWriter()
        // 要赶在 super.onCreate() 注入依赖之前：单例一构造就可能在后台记日志，比如恢复保存的会话。
        // Firebase 由它自己的 ContentProvider 在此之前初始化，这时已经可用。
        // 警告多是请求失败这类预料之中的问题，只留作崩溃报告的上下文；Error 及以上才单独上报为非致命异常。
        Logger.addLogWriter(fileLogWriter)
        Logger.addLogWriter(CrashlyticsLogWriter(minCrashSeverity = Severity.Error))
        super.onCreate()
        appLogs.start(fileLogWriter)
        appLogs.installCrashHandler()
        diagnostics.syncOnChanges()
        classReminders.syncOnChanges()
        // 监听进程而不是页面生命周期，切换分页、进出子页面和转屏都不算进入前台。
        val isForeground = ProcessLifecycleOwner.get().lifecycle.currentStateFlow
            .map { it.isAtLeast(Lifecycle.State.STARTED) }
        refresher.refreshOnForeground(isForeground)
        updates.checkOnForeground(isForeground)
    }
}
