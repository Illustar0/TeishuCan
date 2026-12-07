package com.illustar0.teishucan.widget

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.platform.toNSData
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Foundation.NSDataWritingAtomic
import platform.Foundation.NSError
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfURL
import platform.Foundation.writeToURL

private val log = Logger.withTag("TeishuCan.IosClassWidget")

/** 快照放在主应用和小组件扩展共用的 App Group 容器里；找不到可用的容器时既不读也不写。 */
internal class AppGroupWidgetSnapshotStorage : WidgetSnapshotStorage {
    private val snapshotFileUrl: NSURL? by lazy(::resolveSnapshotFileUrl)

    override fun read(): String? {
        val fileUrl = snapshotFileUrl ?: return null
        return memScoped {
            val errorPtr = alloc<ObjCObjectVar<NSError?>>()
            NSString.stringWithContentsOfURL(fileUrl, encoding = NSUTF8StringEncoding, error = errorPtr.ptr)
        }
    }

    override fun write(payload: String): Boolean {
        val fileUrl = snapshotFileUrl ?: return false
        val data = payload.encodeToByteArray().toNSData()
        return memScoped {
            val errorPtr = alloc<ObjCObjectVar<NSError?>>()
            val ok = data.writeToURL(fileUrl, options = NSDataWritingAtomic, error = errorPtr.ptr)
            if (!ok) {
                log.w { "Failed to write widget snapshot: ${errorPtr.value?.localizedDescription}" }
            }
            ok
        }
    }

    private fun resolveSnapshotFileUrl(): NSURL? {
        val resolved = resolveSystemAppGroupContainer()
        if (resolved == null) {
            log.w { "No accessible App Group container found; skipped widget snapshot access" }
            return null
        }
        if (resolved.groupId != DefaultWidgetAppGroupId) {
            log.i { "Using re-signed App Group container '${resolved.groupId}'" }
        }
        return resolved.containerUrl.URLByAppendingPathComponent(WidgetSnapshotFileName)
    }
}
