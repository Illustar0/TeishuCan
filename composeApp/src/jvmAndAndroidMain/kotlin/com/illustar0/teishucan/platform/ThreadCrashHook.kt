package com.illustar0.teishucan.platform

/** 用线程的默认未捕获异常处理器实现 [PlatformEnvironment.installFatalCrashHook]。 */
internal fun installThreadFatalCrashHook(onFatalCrash: (contextLabel: String, throwable: Throwable) -> Unit) {
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        try {
            onFatalCrash(thread.name, throwable)
        } catch (_: Throwable) {
            // 崩溃路径不能掩盖原异常或阻碍系统终止进程，始终转交给下游处理器。
        } finally {
            previous?.uncaughtException(thread, throwable)
        }
    }
}
