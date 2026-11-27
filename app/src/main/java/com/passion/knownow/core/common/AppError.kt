package com.passion.knownow.core.common

import com.passion.knownow.data.network.HttpStatusException
import java.io.IOException

/** A small, UI-friendly vocabulary for the failures the app actually has to explain. */
sealed interface AppError {
    data object Offline : AppError
    data class RateLimited(val retryAfterSeconds: Long? = null) : AppError
    data class Http(val code: Int) : AppError
    data object Storage : AppError
    data class Unknown(val message: String) : AppError
}

fun Throwable.toAppError(): AppError = when (this) {
    is HttpStatusException -> when (code) {
        401, 403 -> AppError.RateLimited()
        429 -> AppError.RateLimited()
        else -> AppError.Http(code)
    }
    is IOException -> AppError.Offline
    else -> AppError.Unknown(message ?: "Something went wrong")
}

fun AppError.userMessage(): String = when (this) {
    AppError.Offline -> "No connection. Try again when you're back online."
    is AppError.RateLimited -> "GitHub is rate-limiting requests. Try again later or add a token in Settings."
    is AppError.Http -> "The server returned HTTP $code."
    AppError.Storage -> "Not enough free space for this download."
    is AppError.Unknown -> message
}
