package com.illustar0.teishucan.platform

/** 接收用户诊断上报开关变化的平台遥测与崩溃收集后端。 */
interface DiagnosticsBackend {
    val isSupported: Boolean

    fun setCollectionEnabled(isEnabled: Boolean)
}
