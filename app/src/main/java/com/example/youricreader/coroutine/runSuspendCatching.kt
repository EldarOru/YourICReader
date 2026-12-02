package com.example.youricreader.coroutine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Captures recoverable failures while propagating cancellation, including I/O interrupted by it. */
internal suspend inline fun <T> runSuspendCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (error: Exception) {
    currentCoroutineContext().ensureActive()
    if (error is CancellationException) throw error
    Result.failure(error)
}
