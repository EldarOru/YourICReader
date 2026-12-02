package com.example.youricreader.coroutine

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RunSuspendCatchingTest {
    @Test
    fun `captures ordinary failure and returns successful values`() = runTest {
        val failure = IOException("Storage unavailable")
        assertSame(failure, runSuspendCatching { throw failure }.exceptionOrNull())
        assertEquals(100, runSuspendCatching { 100 }.getOrThrow())
    }

    @Test
    fun `explicit cancellation is propagated even before the job is cancelled`() {
        assertThrows(CancellationException::class.java) {
            runBlocking {
                runSuspendCatching { throw CancellationException("Scan stopped") }
            }
        }
    }

    @Test
    fun `io failure caused by cancellation never reaches failure handlers`() = runTest {
        var isFailureHandled = false
        val job = launch {
            runSuspendCatching {
                try {
                    awaitCancellation()
                } finally {
                    throw IOException("Connection closed during cancellation")
                }
            }.onFailure { isFailureHandled = true }
        }
        runCurrent()
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertFalse(isFailureHandled)
    }
}
