package com.github.kusl.seal.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressThrottleTest {

    @Test
    fun `lets one update through per interval`() {
        var now = 1_000L
        val throttle = ProgressThrottle(300) { now }
        assertTrue(throttle.tryAcquire())
        now += 100
        assertFalse(throttle.tryAcquire())
        now += 199
        assertFalse(throttle.tryAcquire())
        now += 1
        assertTrue(throttle.tryAcquire())
    }

    @Test
    fun `log buffer keeps the newest lines and skips blanks`() {
        val log = LogBuffer(3)
        listOf("a", "", "b", "c", "  ", "d").forEach(log::add)
        assertEquals(listOf("b", "c", "d"), log.snapshot())
        log.addAll("e\nf")
        assertEquals(listOf("d", "e", "f"), log.snapshot())
    }

    @Test
    fun `task states group correctly`() {
        assertTrue(TaskState.RUNNING.isActive)
        assertTrue(TaskState.SAVING.isActive)
        assertFalse(TaskState.QUEUED.isActive)
        assertTrue(TaskState.CANCELED.isFinished)
        assertFalse(TaskState.STARTING.isFinished)
    }
}
