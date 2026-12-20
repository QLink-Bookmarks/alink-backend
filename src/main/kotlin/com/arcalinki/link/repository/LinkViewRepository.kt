package com.arcalinki.link.repository

import com.arcalinki.link.domain.LinkView

interface LinkViewRepository {
    suspend fun insert(view: LinkView)

    suspend fun findAllByLinkId(linkId: Long): List<LinkView>
}
