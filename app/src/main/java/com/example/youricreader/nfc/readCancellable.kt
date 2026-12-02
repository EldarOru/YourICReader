package com.example.youricreader.nfc

import java.io.Closeable
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/** Closes blocking I/O on cancellation as well as on success and failure. */
internal suspend fun <T> readCancellable(
    resource: Closeable,
    dispatcher: CoroutineDispatcher,
    read: () -> T,
): T = coroutineScope {
    suspendCancellableCoroutine { continuation ->
        val worker = launch(dispatcher) {
            try {
                val result = resource.use {
                    ensureActive()
                    read()
                }
                continuation.resume(result)
            } catch (error: Exception) {
                continuation.resumeWithException(error)
            }
        }
        continuation.invokeOnCancellation {
            // Android NFC explicitly supports close() from another thread to interrupt I/O.
            try {
                resource.close()
            } catch (_: java.io.IOException) {
                // Cancellation still wins if the connection has already been disconnected.
            } finally {
                worker.cancel()
            }
        }
    }
}
