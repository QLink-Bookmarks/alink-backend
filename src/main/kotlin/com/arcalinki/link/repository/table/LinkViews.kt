package com.arcalinki.link.repository.table

import com.arcalinki.link.domain.LinkView
import com.arcalinki.user.repository.table.Users
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object LinkViews : Table("link_views") {
    val id = long("id").autoIncrement()
    val linkId = reference("link_id", Links.id, onDelete = ReferenceOption.CASCADE)
    val userId = reference("user_id", Users.id, onDelete = ReferenceOption.CASCADE)
    val viewedAt = timestamp("viewed_at")

    override val primaryKey = PrimaryKey(id)

    init {
        index("link_views_user_id_viewed_at_link_id_idx", false, userId, viewedAt, linkId)
        index("link_views_link_id_user_id_viewed_at_idx", false, linkId, userId, viewedAt)
    }
}

fun ResultRow.toLinkViewDomain(): LinkView =
    LinkView(
        id = this[LinkViews.id],
        linkId = this[LinkViews.linkId],
        userId = this[LinkViews.userId],
        viewedAt = this[LinkViews.viewedAt].toKotlinInstant(),
    )

fun UpdateBuilder<*>.fromDomain(view: LinkView) {
    this[LinkViews.linkId] = view.linkId
    this[LinkViews.userId] = view.userId
    this[LinkViews.viewedAt] =
        view.viewedAt
            .toJavaInstant()
}
