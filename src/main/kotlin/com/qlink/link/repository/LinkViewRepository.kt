package com.qlink.link.repository

import com.qlink.link.domain.LinkView

interface LinkViewRepository {
    suspend fun insert(view: LinkView)

    suspend fun findAllByLinkId(linkId: Long): List<LinkView>
}
