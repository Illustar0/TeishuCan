package com.illustar0.teishucan.widget

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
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
private const val SecondaryWidgetId = 78

private fun sharedWidgetSpecs() = listOf(
    ClassWidgetSpec(NextClassWidgetReceiver::class, NextClassWidget::class, ::NextClassWidget),
    ClassWidgetSpec(
        NextClassTimeWidgetReceiver::class,
        NextClassWidget::class,
        ::NextClassWidget,
        publishesSystemPreview = false,
    ),
)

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
    fun allStandardWidgetSpecsPublishSystemPreviews() {
        assertTrue(ClassWidgetSpecs.all { it.publishesSystemPreview })
    }

    @Test
    fun systemPreviewsExcludeOptedOutReceiversSharingTheSameWidgetClass() {
        val (primary, secondary) = sharedWidgetSpecs()

        val previews = previewableWidgetSpecs(listOf(secondary, primary))

        assertEquals(listOf(primary), previews)
    }

    @Test
    fun sharedWidgetClassRoutesIdsByReceiverRegardlessOfPreviewPolicy() {
        val specs = sharedWidgetSpecs()
        val providers = specs.map { ClassWidgetProvider(it.receiver, lazy(it.createWidget)) }
        val idsByReceiver = mapOf(
            NextClassWidgetReceiver::class to intArrayOf(NextClassWidgetId),
            NextClassTimeWidgetReceiver::class to intArrayOf(SecondaryWidgetId),
        )

        val placed = resolvePlacedWidgets(providers, idsByReceiver::getValue)

        assertEquals(ExpectedPlacedGroupCount, placed.size)
        assertSame(providers[0].widget, placed[0].widget)
        assertContentEquals(intArrayOf(NextClassWidgetId), placed[0].appWidgetIds)
        assertSame(providers[1].widget, placed[1].widget)
        assertContentEquals(intArrayOf(SecondaryWidgetId), placed[1].appWidgetIds)
    }

    @Test
    fun resolvePlacedWidgetsReturnsNoGroupsWhenNoWidgetsArePlaced() {
        val providers = ClassWidgetSpecs.map { ClassWidgetProvider(it.receiver, it.widgetClass) }

        assertTrue(resolvePlacedWidgets(providers) { IntArray(0) }.isEmpty())
    }

    @Test
    fun resolvePlacedWidgetsGroupsAllIdsForTheOnlyPlacedReceiver() {
        val providers = ClassWidgetSpecs.map { ClassWidgetProvider(it.receiver, it.widgetClass) }
        val idsByReceiver = mapOf(
            TodayClassesWidgetReceiver::class to intArrayOf(FirstTodayWidgetId, SecondTodayWidgetId),
        )

        val todayOnly = resolvePlacedWidgets(providers) { idsByReceiver[it] ?: IntArray(0) }

        val onlyGroup = todayOnly.single()
        assertEquals(TodayClassesWidget::class, onlyGroup.widget)
        assertContentEquals(intArrayOf(FirstTodayWidgetId, SecondTodayWidgetId), onlyGroup.appWidgetIds)
    }

    @Test
    fun resolvePlacedWidgetsRoutesAppWidgetIdsOnlyToTheirOwningWidget() {
        val providers = ClassWidgetSpecs.map { ClassWidgetProvider(it.receiver, it.widgetClass) }
        val idsByReceiver = mapOf(
            NextClassWidgetReceiver::class to intArrayOf(NextClassWidgetId),
            TodayClassesWidgetReceiver::class to intArrayOf(FirstTodayWidgetId),
        )

        val mixed = resolvePlacedWidgets(providers) { idsByReceiver[it] ?: IntArray(0) }

        assertEquals(ExpectedPlacedGroupCount, mixed.size)
        assertEquals(NextClassWidget::class, mixed[0].widget)
        assertContentEquals(intArrayOf(NextClassWidgetId), mixed[0].appWidgetIds)
        assertEquals(TodayClassesWidget::class, mixed[1].widget)
        assertContentEquals(intArrayOf(FirstTodayWidgetId), mixed[1].appWidgetIds)
    }
}
