package com.qlink.link.domain

import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class LinkTimeWindowPolicy(
    now: Instant,
) {
    val recentSince: Instant = now - RECENT_WINDOW

    private companion object {
        val RECENT_WINDOW = 96.hours
    }
}
