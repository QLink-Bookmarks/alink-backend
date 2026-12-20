package com.arcalinki.link.repository

import com.arcalinki.link.domain.LinkView
import com.arcalinki.link.repository.table.LinkViews
import com.arcalinki.link.repository.table.fromDomain
import com.arcalinki.link.repository.table.toLinkViewDomain
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll

class DbLinkViewRepository : LinkViewRepository {
    override suspend fun insert(view: LinkView) {
        LinkViews.insert { it.fromDomain(view) }
    }

    override suspend fun findAllByLinkId(linkId: Long): List<LinkView> =
        LinkViews
            .selectAll()
            .where { LinkViews.linkId eq linkId }
            .map { it.toLinkViewDomain() }
}
