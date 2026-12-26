package com.illustar0.teishucan

import android.app.Application
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import co.touchlab.kermit.ExperimentalKermitApi
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import co.touchlab.kermit.crashlytics.CrashlyticsLogWriter
import com.illustar0.teishucan.data.FileLogWriter
import com.illustar0.teishucan.di.AndroidAppGraph
import com.illustar0.teishucan.di.AndroidAppGraphOwner
import com.illustar0.teishucan.di.createAndroidAppGraph
import kotlinx.coroutines.flow.map

class TeishuCanApplication : Application(), AndroidAppGraphOwner {
    override lateinit var appGraph: AndroidAppGraph
        private set

    @OptIn(ExperimentalKermitApi::class)
    override fun onCreate() {
        val fileLogWriter = FileLogWriter()
        // 赶在构建依赖图之前挂载：单例一构造就可能在后台记日志，比如恢复保存的会话。
        // Firebase 由它自己的 ContentProvider 在此之前初始化，这时已经可用。
        // 警告多是请求失败这类预料之中的问题，只留作崩溃报告的上下文；Error 及以上才单独上报为非致命异常。
        Logger.addLogWriter(fileLogWriter)
        Logger.addLogWriter(CrashlyticsLogWriter(minCrashSeverity = Severity.Error))
        super.onCreate()
        appGraph = createAndroidAppGraph(applicationContext) {
            applicationContext.resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() }
        }
        // 监听进程而不是页面生命周期，切换分页、进出子页面和转屏都不算进入前台。
        val isForeground = ProcessLifecycleOwner.get().lifecycle.currentStateFlow
            .map { it.isAtLeast(Lifecycle.State.STARTED) }
        appGraph.bootstrap.start(fileLogWriter, isForeground)
        appGraph.classWidgets.syncOnChanges(isForeground)
        appGraph.electricityWidgets.syncOnChanges(isForeground)
        appGraph.campusCardWidgets.syncOnChanges(isForeground)
        appGraph.appShortcuts.syncOnChanges(isForeground)
    }
}
