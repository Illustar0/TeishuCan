package com.illustar0.teishucan

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.illustar0.teishucan.widget.ElectricityWidgetConfigureHost
import com.illustar0.teishucan.widget.isValidElectricityWidgetToConfigure

class ElectricityWidgetConfigureActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_CANCELED, resultIntent)

        if (!isValidElectricityWidgetToConfigure(appWidgetId)) {
            finish()
            return
        }

        val transparentBar = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = transparentBar, navigationBarStyle = transparentBar)
        window.isNavigationBarContrastEnforced = false

        setContent {
            ElectricityWidgetConfigureHost(
                appWidgetId = appWidgetId,
                onConfigure = {
                    setResult(RESULT_OK, resultIntent)
                    finish()
                },
                onCancel = ::finish,
            )
        }
    }
}
