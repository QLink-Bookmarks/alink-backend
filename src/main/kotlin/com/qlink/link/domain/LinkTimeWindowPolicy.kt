package com.qlink.link.domain

import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class LinkTimeWindowPolicy(
    private val now: Instant,
) {
    fun recentSince(): Instant = now - 96.hours

    fun recentSince(isRecent: Boolean?): Instant? = if (isRecent == true) recentSince() else null
}
