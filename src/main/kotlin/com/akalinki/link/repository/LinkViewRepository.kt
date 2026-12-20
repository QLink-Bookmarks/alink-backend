package com.akalinki.link.repository

import com.akalinki.link.domain.LinkView

interface LinkViewRepository {
    suspend fun insert(view: LinkView)

    suspend fun findAllByLinkId(linkId: Long): List<LinkView>
}
