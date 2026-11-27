package com.passion.knownow.core.common

import android.util.Log

/**
 * Debug logging goes through one tag so a release build can be filtered in logcat.
 * Callers must never pass the GitHub token or document bodies to this object.
 */
object Logger {
    private const val TAG = "KnowNow"

    fun debug(message: String) {
        Log.d(TAG, message)
    }

    fun warn(message: String, error: Throwable? = null) {
        Log.w(TAG, message, error)
    }

    fun error(message: String, error: Throwable? = null) {
        Log.e(TAG, message, error)
    }
}
