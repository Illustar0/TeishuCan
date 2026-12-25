package com.illustar0.teishucan.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.illustar0.teishucan.di.AndroidAppGraphOwner
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.AppDeepLink
import com.illustar0.teishucan.platform.openAppIntent
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.electricity_widget_picker_confirm_bind
import com.illustar0.teishucan.ui.settings.ElectricityMeterPickerSheet
import com.illustar0.teishucan.ui.settings.resolveSelectedMeterId
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Scaffold

private val ElectricityWidgetProviderClassNames = setOf(
    ElectricityWidgetReceiver::class.java.name,
    MiuiElectricityWidgetReceiver::class.java.name,
)

internal fun isOwnedElectricityWidgetProvider(
    packageName: String,
    appWidgetId: Int,
    providerOf: (Int) -> Pair<String, String>?,
): Boolean {
    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return false
    val (providerPackage, providerClass) = providerOf(appWidgetId) ?: return false
    return providerPackage == packageName && providerClass in ElectricityWidgetProviderClassNames
}

fun Context.isValidElectricityWidgetToConfigure(appWidgetId: Int): Boolean {
    val manager = AppWidgetManager.getInstance(this)
    return isOwnedElectricityWidgetProvider(packageName, appWidgetId) { id ->
        manager?.getAppWidgetInfo(id)?.provider?.let { it.packageName to it.className }
    }
}

@Composable
fun ElectricityWidgetConfigureHost(
    appWidgetId: Int,
    onConfigure: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val appGraph = remember(context) { (context.applicationContext as AndroidAppGraphOwner).appGraph }
    val themeSettings by appGraph.themeRepository.settings.collectAsStateWithLifecycle(initialValue = null)
    val account by appGraph.zzuSession.account.collectAsStateWithLifecycle()
    val meters by appGraph.electricityRepository.meters.collectAsStateWithLifecycle()
    val bindings by appGraph.electricityWidgetBindings.bindings.collectAsStateWithLifecycle(initialValue = null)

    val resolvedTheme = themeSettings ?: return
    if (account == AccountState.Restoring) return
    val resolvedMeters = meters ?: return
    val resolvedBindings = bindings ?: return

    val isDark = resolvedTheme.mode.isDark(isSystemInDarkTheme())
    var selectedMeterId by rememberSaveable(appWidgetId) {
        mutableStateOf(resolveSelectedMeterId(resolvedMeters, resolvedBindings[appWidgetId]))
    }
    LaunchedEffect(resolvedMeters, resolvedBindings, appWidgetId) {
        if (selectedMeterId == null || resolvedMeters.none { it.meter.id == selectedMeterId }) {
            selectedMeterId = resolveSelectedMeterId(resolvedMeters, resolvedBindings[appWidgetId])
        }
    }

    var isSheetVisible by rememberSaveable(appWidgetId) { mutableStateOf(true) }
    var isSubmitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    TeishuCanTheme(settings = resolvedTheme, isDark = isDark) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
        ) {
            ElectricityMeterPickerSheet(
                show = isSheetVisible,
                meters = resolvedMeters,
                selectedMeterId = selectedMeterId,
                confirmButtonText = stringResource(Res.string.electricity_widget_picker_confirm_bind),
                onSelectMeter = { selectedMeterId = it },
                onConfirm = {
                    val targetId = resolveSelectedMeterId(resolvedMeters, selectedMeterId)
                        ?: return@ElectricityMeterPickerSheet
                    if (isSubmitting) return@ElectricityMeterPickerSheet
                    isSubmitting = true
                    scope.launch {
                        appGraph.electricityWidgets.bindMeter(appWidgetId, targetId)
                        onConfigure()
                    }
                },
                onOpenElectricitySettings = {
                    context.startActivity(context.openAppIntent(AppDeepLink.Electricity))
                    onCancel()
                },
                onDismissRequest = {
                    if (!isSubmitting) isSheetVisible = false
                },
                isSignedOut = account == AccountState.SignedOut,
                isSubmitting = isSubmitting,
                onDismissFinished = {
                    if (!isSubmitting) onCancel()
                },
            )
        }
    }
}
