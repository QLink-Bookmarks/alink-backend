package com.qlink.link.domain

import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class LinkTimeWindowPolicy(
    private val now: Instant,
) {
    fun recentSince(): Instant = now - 96.hours

    fun recentSince(isRecent: Boolean?): Instant? = if (isRecent == true) recentSince() else null

    fun frequentViewSince(): Instant = now - 14.days

    fun minFrequentViewCount(): Long = 3L

    fun forgottenSavedAtOrBefore(): Instant = now - 90.days

    fun forgottenViewedAtOrBefore(): Instant = now - 60.days
}
