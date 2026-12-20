package com.arcalinki.support.fixture

import com.arcalinki.link.domain.LinkView
import kotlin.time.Instant

object LinkViewFixture {
    fun createViewOf(
        linkId: Long,
        userId: Long,
        viewedAt: Instant = RandomFixture.randomPastInstant(),
    ): LinkView = LinkView(linkId = linkId, userId = userId, viewedAt = viewedAt)
}
