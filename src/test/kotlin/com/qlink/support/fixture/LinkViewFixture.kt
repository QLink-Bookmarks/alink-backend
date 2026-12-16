package com.qlink.support.fixture

import com.qlink.link.domain.LinkView
import kotlin.time.Instant

object LinkViewFixture {
    fun createViewOf(
        linkId: Long,
        userId: Long,
        viewedAt: Instant = RandomFixture.randomPastInstant(),
    ): LinkView = LinkView(linkId = linkId, userId = userId, viewedAt = viewedAt)
}
