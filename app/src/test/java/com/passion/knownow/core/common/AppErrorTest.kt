package com.passion.knownow.core.common

import com.passion.knownow.data.network.HttpStatusException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AppErrorTest {

    @Test
    fun mapsRateLimitCodes() {
        assertTrue(HttpStatusException(429, "/x").toAppError() is AppError.RateLimited)
        assertTrue(HttpStatusException(403, "/x").toAppError() is AppError.RateLimited)
    }

    @Test
    fun mapsRetiredPageToHttpError() {
        assertEquals(AppError.Http(404), HttpStatusException(404, "/x").toAppError())
    }

    @Test
    fun mapsIOExceptionToOffline() {
        assertEquals(AppError.Offline, IOException("boom").toAppError())
    }

    @Test
    fun everyErrorHasAUserMessage() {
        listOf(
            AppError.Offline,
            AppError.RateLimited(),
            AppError.Http(500),
            AppError.Storage,
            AppError.Unknown("nope"),
        ).forEach { assertTrue(it.userMessage().isNotBlank()) }
    }
}
