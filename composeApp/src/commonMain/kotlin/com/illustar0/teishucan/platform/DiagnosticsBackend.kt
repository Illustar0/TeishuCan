package com.illustar0.teishucan.platform

/** 接收用户诊断上报开关变化的平台遥测与崩溃收集后端。 */
interface DiagnosticsBackend {
    val isSupported: Boolean

    /** 是否为调试构建。调试构建始终不上报，以免开发数据混进正式版统计。 */
    val isDebugBuild: Boolean

    fun setCollectionEnabled(isEnabled: Boolean)
}
