package com.akalinki.common.error

internal fun Throwable?.messageOrFallback(fallback: String): String =
    this
        ?.message
        ?.takeIf { it.isNotBlank() }
        ?: fallback
