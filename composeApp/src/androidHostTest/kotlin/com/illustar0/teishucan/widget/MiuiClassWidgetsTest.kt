package com.illustar0.teishucan.widget

import android.appwidget.AppWidgetManager
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.fail

private const val FirstPlacedId = 31
private const val SecondPlacedId = 57

class MiuiClassWidgetsTest {
    @Test
    fun missingActionPassesThroughWithoutQueryingIds() {
        val broadcast = resolveMiuiWidgetBroadcast(null) { fail("Unexpected widget ID query") }

        assertSame(MiuiWidgetBroadcast.PassThrough, broadcast)
    }

    @Test
    fun standardUpdatePassesThroughWithoutQueryingIds() {
        val broadcast = resolveMiuiWidgetBroadcast(AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            fail("Unexpected widget ID query")
        }

        assertSame(MiuiWidgetBroadcast.PassThrough, broadcast)
    }

    @Test
    fun miuiUpdateIsIgnoredWhenWidgetManagerIsUnavailable() {
        val broadcast = resolveMiuiWidgetBroadcast(MiuiAppWidgetUpdateAction) { null }

        assertSame(MiuiWidgetBroadcast.Ignore, broadcast)
    }

    @Test
    fun miuiUpdateIsIgnoredWhenNoWidgetsArePlaced() {
        val broadcast = resolveMiuiWidgetBroadcast(MiuiAppWidgetUpdateAction) { IntArray(0) }

        assertSame(MiuiWidgetBroadcast.Ignore, broadcast)
    }

    @Test
    fun miuiUpdateIncludesAllPlacedIdsForTheReceiver() {
        val broadcast = resolveMiuiWidgetBroadcast("miui.appwidget.action.APPWIDGET_UPDATE") {
            intArrayOf(FirstPlacedId, SecondPlacedId)
        }

        val update = assertIs<MiuiWidgetBroadcast.Update>(broadcast)
        assertContentEquals(intArrayOf(FirstPlacedId, SecondPlacedId), update.appWidgetIds)
    }
}
