package com.xaarlox.microgrid_ems.domain.util

import kotlinx.coroutines.CancellationException

/**
 * Runs a suspend operation and wraps the outcome in a [Result].
 * Unlike `runCatching`, it does not catch [CancellationException],
 * so structured concurrency of coroutines is preserved.
 */
suspend fun <T> safeCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

/** User-facing error message */
fun Throwable.userMessage(prefix: String): String =
    "$prefix: ${message ?: this::class.simpleName ?: "невідома помилка"}"