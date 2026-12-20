package com.arcalinki.link.domain

import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

internal const val MIN_FREQUENT_VIEW_COUNT = 3L

class LinkTimeWindowPolicy(
    private val now: Instant,
) {
    fun recentSince(): Instant = now - 96.hours

    fun recentSince(isRecent: Boolean?): Instant? = if (isRecent == true) recentSince() else null

    fun frequentViewSince(): Instant = now - 14.days

    fun forgottenSavedAtOrBefore(): Instant = now - 90.days

    fun forgottenViewedAtOrBefore(): Instant = now - 60.days
}
