package com.illustar0.teishucan.widget

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val BaseElapsed = 10.seconds
private val WithinWindowElapsed = 10.seconds + 400.milliseconds
private val ExactBoundaryElapsed = 11.seconds
private val ExpiredElapsed = 11.seconds + 1.milliseconds
private val RewoundElapsed = 9.seconds

class ClassWidgetsTest {
    @Test
    fun isSnapshotFreshAcceptsRecentSnapshotsAndRejectsStaleOrMissingTimestamps() {
        assertFalse(isSnapshotFresh(cachedElapsed = null, nowElapsed = BaseElapsed))
        assertTrue(isSnapshotFresh(cachedElapsed = BaseElapsed, nowElapsed = WithinWindowElapsed))
        assertTrue(isSnapshotFresh(cachedElapsed = BaseElapsed, nowElapsed = ExactBoundaryElapsed))
        assertFalse(isSnapshotFresh(cachedElapsed = BaseElapsed, nowElapsed = ExpiredElapsed))
        assertFalse(isSnapshotFresh(cachedElapsed = BaseElapsed, nowElapsed = RewoundElapsed))
    }
}
