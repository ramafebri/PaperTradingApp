package org.trading.project.session

import kotlinx.coroutines.CancellationException

interface DiagnosticLogger {
    fun error(message: String, error: Throwable)
}

fun userMessage(error: Throwable): String = when (error) {
    is IllegalArgumentException -> error.message ?: "Please check the order details"
    else -> "The operation could not be completed. Please retry."
}

suspend fun <T> recoverOperation(operation: suspend () -> T): Result<T> = try {
    Result.success(operation())
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (error: Exception) {
    Result.failure(error)
}
