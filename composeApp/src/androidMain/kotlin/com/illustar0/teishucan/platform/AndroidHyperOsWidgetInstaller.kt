package com.illustar0.teishucan.platform

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.core.content.getSystemService
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.illustar0.teishucan.data.ElectricityWidgetBindings
import com.illustar0.teishucan.widget.MiuiCampusCardWidgetReceiver
import com.illustar0.teishucan.widget.MiuiElectricityWidgetReceiver
import com.illustar0.teishucan.widget.MiuiNextClassTimeWidgetReceiver
import com.illustar0.teishucan.widget.MiuiNextClassWidgetReceiver
import com.illustar0.teishucan.widget.MiuiTodayClassesWidgetReceiver
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException

private const val ShortcutAppOp = 10017

@SingleIn(AppScope::class)
@Inject
class AndroidHyperOsWidgetInstaller(
    context: Context,
    electricityWidgetBindings: ElectricityWidgetBindings,
) : HyperOsWidgetInstaller by HyperOsWidgetRequests(AndroidWidgetGateway(context, electricityWidgetBindings))

internal interface HyperOsWidgetGateway {
    val hasActivity: Boolean
    fun hasExportedReceiver(): Boolean
    fun checkAppOp(operation: Int): Int
    suspend fun enqueueElectricityMeter(meterId: String)
    fun sendInstall(receiver: Class<out GlanceAppWidgetReceiver>)
    suspend fun openPermissionEditor(): Boolean
    suspend fun openAppDetails(): Boolean
}

internal class HyperOsWidgetRequests(private val gateway: HyperOsWidgetGateway) : HyperOsWidgetInstaller {
    override fun isLauncherSupported(): Boolean = safely(false) { gateway.hasExportedReceiver() }

    override fun isShortcutPermissionGranted(): Boolean = safely(false) { hasShortcutPermission() }

    private fun hasShortcutPermission(): Boolean = gateway.checkAppOp(ShortcutAppOp) == AppOpsManager.MODE_ALLOWED

    override suspend fun requestInstall(request: HyperOsWidgetRequest): HyperOsWidgetInstallResult =
        safely(HyperOsWidgetInstallResult.Failed) {
            when {
                !gateway.hasExportedReceiver() -> HyperOsWidgetInstallResult.Unsupported
                !hasShortcutPermission() -> HyperOsWidgetInstallResult.PermissionRequired
                else -> {
                    if (request is HyperOsWidgetRequest.Electricity) {
                        gateway.enqueueElectricityMeter(request.meterId)
                    }
                    gateway.sendInstall(request.receiverClass())
                    HyperOsWidgetInstallResult.Sent
                }
            }
        }

    override suspend fun openPermissionSettingsAndRetry(request: HyperOsWidgetRequest): HyperOsWidgetInstallResult? {
        if (!gateway.hasActivity) return HyperOsWidgetInstallResult.Failed
        return safely(HyperOsWidgetInstallResult.Failed) {
            val returned = try {
                gateway.openPermissionEditor()
            } catch (cause: CancellationException) {
                throw cause
            } catch (_: RuntimeException) {
                if (!gateway.hasActivity) return@safely HyperOsWidgetInstallResult.Failed
                gateway.openAppDetails()
            }
            if (!returned) return@safely null
            requestInstall(request).takeUnless { it == HyperOsWidgetInstallResult.PermissionRequired }
        }
    }

    private inline fun <T> safely(fallback: T, block: () -> T): T = try {
        block()
    } catch (cause: CancellationException) {
        throw cause
    } catch (_: Exception) {
        fallback
    }
}

private fun HyperOsWidgetRequest.receiverClass(): Class<out GlanceAppWidgetReceiver> = when (this) {
    HyperOsWidgetRequest.NextClass -> MiuiNextClassWidgetReceiver::class.java
    HyperOsWidgetRequest.NextClassTime -> MiuiNextClassTimeWidgetReceiver::class.java
    HyperOsWidgetRequest.TodayClasses -> MiuiTodayClassesWidgetReceiver::class.java
    is HyperOsWidgetRequest.Electricity -> MiuiElectricityWidgetReceiver::class.java
    HyperOsWidgetRequest.CampusCard -> MiuiCampusCardWidgetReceiver::class.java
}

private class AndroidWidgetGateway(
    private val context: Context,
    private val electricityWidgetBindings: ElectricityWidgetBindings,
) : HyperOsWidgetGateway {
    override val hasActivity: Boolean get() = AndroidActivityHolder.activity != null

    private fun installIntent() = Intent("com.miui.home.launcher.action.INSTALL_WIDGET")
        .setClassName("com.miui.home", "com.miui.home.launcher.InstallWidgetReceiver")

    override fun hasExportedReceiver(): Boolean =
        context.packageManager.queryBroadcastReceivers(installIntent(), 0).any { it.activityInfo?.exported == true }

    override fun checkAppOp(operation: Int): Int {
        val manager = checkNotNull(context.getSystemService<AppOpsManager>())
        val checkOp = AppOpsManager::class.java.getMethod(
            "checkOpNoThrow",
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            String::class.java,
        )
        return checkOp.invoke(manager, operation, Process.myUid(), context.packageName) as Int
    }

    override suspend fun enqueueElectricityMeter(meterId: String) {
        electricityWidgetBindings.enqueuePendingInstall(meterId, Clock.System.now())
    }

    override fun sendInstall(receiver: Class<out GlanceAppWidgetReceiver>) {
        val provider = ComponentName(context, receiver)
        val intent = installIntent()
            .putExtra("miui.intent.extra.provider_component_name", provider)
            .putExtra("android.intent.extra.UID", Process.myUid())
            .putExtra("packageName", provider.packageName)
            .putExtra("className", provider.className)
            .putExtra("skipConfirmDialog", true)
            .putExtra("install-widget", true)
        context.sendBroadcast(intent)
    }

    override suspend fun openPermissionEditor(): Boolean {
        val intent = Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", context.packageName)
        return AndroidActivityHolder.request(StartActivityForResult(), intent) != null
    }

    override suspend fun openAppDetails(): Boolean {
        val uri = Uri.fromParts("package", context.packageName, null)
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
        return AndroidActivityHolder.request(StartActivityForResult(), intent) != null
    }
}
