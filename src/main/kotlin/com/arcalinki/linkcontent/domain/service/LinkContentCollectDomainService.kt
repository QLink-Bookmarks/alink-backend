package com.arcalinki.linkcontent.domain.service

import com.arcalinki.link.domain.Link
import com.arcalinki.linkcontent.domain.CollectAction
import com.arcalinki.linkcontent.domain.LinkContent
import com.arcalinki.linkcontent.dto.CollectPreparation
import kotlin.time.Instant

object LinkContentCollectDomainService {
    fun prepare(
        claimed: LinkContent,
        link: Link?,
        now: Instant,
    ): CollectPreparation =
        when {
            claimed.hasExceededClaims() -> CollectPreparation(action = CollectAction.GIVE_UP, next = claimed.giveUp())

            link == null -> CollectPreparation(action = CollectAction.LINK_GONE, next = null)

            !link.hasUrl(
                claimed.sourceUrl,
            ) -> CollectPreparation(action = CollectAction.URL_CHANGED, next = claimed.release(now))

            else -> CollectPreparation(action = CollectAction.COLLECT, next = claimed)
        }
}
