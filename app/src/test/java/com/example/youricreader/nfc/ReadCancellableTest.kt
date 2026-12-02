package com.example.youricreader.nfc

import java.io.Closeable
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadCancellableTest {
    @Test
    fun `cancellation closes and interrupts a blocking connection`() = runBlocking {
        val started = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val resource = Closeable { closed.countDown() }
        val job = launch(Dispatchers.Default) {
            readCancellable(resource, Dispatchers.IO) {
                started.countDown()
                check(closed.await(5, TimeUnit.SECONDS))
                throw IOException("Connection closed")
            }
        }
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
        } finally {
            job.cancelAndJoin()
        }
        assertTrue(job.isCancelled)
        assertTrue(closed.await(1, TimeUnit.SECONDS))
    }
}
