package com.illustar0.teishucan.platform

import okio.Path

/** 跨平台文件保存与系统分享出口，屏蔽各端选择器与权限授权细节。 */
interface DocumentExporter {
    /** 拉起系统保存面板将 [content] 存为指定扩展名的文件；用户取消选择时返回 `false`。 */
    suspend fun saveTextDocument(
        suggestedName: String,
        extension: String,
        content: String,
    ): Boolean

    /** 拉起系统分享面板导出已落盘的 [path]。 */
    suspend fun shareFile(path: Path)
}
