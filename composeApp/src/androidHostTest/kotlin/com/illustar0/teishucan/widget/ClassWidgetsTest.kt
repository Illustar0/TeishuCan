package com.illustar0.teishucan.widget

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val BaseElapsed = 10.seconds
private val WithinWindowElapsed = 10.seconds + 400.milliseconds
private val ExactBoundaryElapsed = 11.seconds
private val ExpiredElapsed = 11.seconds + 1.milliseconds
private val RewoundElapsed = 9.seconds

private const val ExpectedProviderCount = 3
private const val ExpectedPlacedGroupCount = 2
private const val FirstTodayWidgetId = 41
private const val SecondTodayWidgetId = 42
private const val NextClassWidgetId = 77

class ClassWidgetsTest {
    @Test
    fun isSnapshotFreshAcceptsRecentSnapshotsAndRejectsStaleOrMissingTimestamps() {
        assertFalse(isSnapshotFresh(cachedElapsed = null, nowElapsed = BaseElapsed))
        assertTrue(isSnapshotFresh(cachedElapsed = BaseElapsed, nowElapsed = WithinWindowElapsed))
        assertTrue(isSnapshotFresh(cachedElapsed = BaseElapsed, nowElapsed = ExactBoundaryElapsed))
        assertFalse(isSnapshotFresh(cachedElapsed = BaseElapsed, nowElapsed = ExpiredElapsed))
        assertFalse(isSnapshotFresh(cachedElapsed = BaseElapsed, nowElapsed = RewoundElapsed))
    }

    @Test
    fun classWidgetSpecsPairEachReceiverWithItsOwnDistinctWidgetClass() {
        assertEquals(ExpectedProviderCount, ClassWidgetSpecs.size)
        assertEquals(
            listOf(
                NextClassWidgetReceiver::class to NextClassWidget::class,
                NextClassTimeWidgetReceiver::class to NextClassTimeWidget::class,
                TodayClassesWidgetReceiver::class to TodayClassesWidget::class,
            ),
            ClassWidgetSpecs.map { it.receiver to it.widgetClass },
        )
        assertEquals(ExpectedProviderCount, ClassWidgetSpecs.map { it.receiver }.toSet().size)
        assertEquals(ExpectedProviderCount, ClassWidgetSpecs.map { it.widgetClass }.toSet().size)
    }

    @Test
    fun resolvePlacedWidgetsRoutesAppWidgetIdsOnlyToTheirOwningWidget() {
        val providers = ClassWidgetSpecs.map { ClassWidgetProvider(it.receiver, it.widgetClass) }

        assertTrue(resolvePlacedWidgets(providers) { IntArray(0) }.isEmpty())

        val todayOnly = resolvePlacedWidgets(providers) { receiver ->
            when (receiver) {
                TodayClassesWidgetReceiver::class -> intArrayOf(FirstTodayWidgetId, SecondTodayWidgetId)
                else -> IntArray(0)
            }
        }
        val onlyGroup = todayOnly.single()
        assertEquals(TodayClassesWidget::class, onlyGroup.widget)
        assertContentEquals(intArrayOf(FirstTodayWidgetId, SecondTodayWidgetId), onlyGroup.appWidgetIds)

        val mixed = resolvePlacedWidgets(providers) { receiver ->
            when (receiver) {
                NextClassWidgetReceiver::class -> intArrayOf(NextClassWidgetId)
                TodayClassesWidgetReceiver::class -> intArrayOf(FirstTodayWidgetId)
                else -> IntArray(0)
            }
        }
        assertEquals(ExpectedPlacedGroupCount, mixed.size)
        assertEquals(NextClassWidget::class, mixed[0].widget)
        assertContentEquals(intArrayOf(NextClassWidgetId), mixed[0].appWidgetIds)
        assertEquals(TodayClassesWidget::class, mixed[1].widget)
        assertContentEquals(intArrayOf(FirstTodayWidgetId), mixed[1].appWidgetIds)
    }
}
