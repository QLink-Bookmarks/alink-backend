package com.arcalinki.link.repository.table

import com.arcalinki.ai.repository.table.AiJobs
import com.arcalinki.folder.repository.table.Folders
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.domain.SourceType
import com.arcalinki.user.repository.table.Users
import org.jetbrains.exposed.v1.core.Expression
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.TextColumnType
import org.jetbrains.exposed.v1.core.concat
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.Clock
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object Links : Table("links") {
    val id = long("id").autoIncrement()
    val ownerId = reference("owner_id", Users.id, onDelete = ReferenceOption.CASCADE)
    val folderId =
        reference("folder_id", Folders.id, onDelete = ReferenceOption.SET_NULL).nullable()
    val url = text("url")
    val title = varchar("title", 300)
    val summary = text("summary").nullable()
    val memo = text("memo").nullable()
    val tags = array<String>("tags", TextColumnType()).default(emptyList())
    val searchText = text("search_text").default("")
    val thumbnailUrl = text("thumbnail_url").nullable()
    val faviconUrl = text("favicon_url").nullable()
    val isVideo = bool("is_video").default(false)
    val sourceType = enumerationByName<SourceType>("source_type", 30)
    val status = enumerationByName<LinkStatus>("status", 1).default(LinkStatus.C)
    val lastAiJobId = reference("last_ai_job_id", AiJobs.id, onDelete = ReferenceOption.SET_NULL).nullable()
    val favoriteAt = timestamp("favorite_at").nullable()
    val forgottenExcludedAt = timestamp("forgotten_excluded_at").nullable()
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)
    val turnsPublicAt = timestamp("turns_public_at").nullable()

    override val primaryKey = PrimaryKey(id)

    init {
        index("links_owner_id_idx", false, ownerId)
        index("links_owner_id_created_at_id_idx", false, ownerId, createdAt, id)
        index("links_folder_id_idx", false, folderId)
        index("links_status_idx", false, status)
        index("links_last_ai_job_id_idx", false, lastAiJobId)
        index("links_tags_idx", false, tags, indexType = "GIN")
    }
}

fun ResultRow.toLinkDomain(): Link =
    Link(
        id = this[Links.id],
        ownerId = this[Links.ownerId],
        folderId = this[Links.folderId],
        url = this[Links.url],
        title = this[Links.title],
        summary = this[Links.summary],
        memo = this[Links.memo],
        tags = this[Links.tags],
        thumbnailUrl = this[Links.thumbnailUrl],
        faviconUrl = this[Links.faviconUrl],
        isVideo = this[Links.isVideo],
        sourceType = this[Links.sourceType],
        status = this[Links.status],
        lastAiJobId = this[Links.lastAiJobId],
        favoriteAt = this[Links.favoriteAt]?.toKotlinInstant(),
        createdAt = this[Links.createdAt].toKotlinInstant(),
        updatedAt = this[Links.updatedAt].toKotlinInstant(),
        turnsPublicAt = this[Links.turnsPublicAt]?.toKotlinInstant(),
        forgottenExcludedAt = this[Links.forgottenExcludedAt]?.toKotlinInstant(),
    )

fun UpdateBuilder<*>.fromDomain(link: Link) {
    this[Links.ownerId] = link.ownerId
    this[Links.folderId] = link.folderId
    this[Links.turnsPublicAt] =
        link.turnsPublicAt
            ?.toJavaInstant()
    this[Links.url] = link.url
    this[Links.title] = link.title
    this[Links.summary] = link.summary
    this[Links.memo] = link.memo
    this[Links.tags] = link.tags
    this[Links.searchText] = link.searchText()
    this[Links.thumbnailUrl] = link.thumbnailUrl
    this[Links.faviconUrl] = link.faviconUrl
    this[Links.isVideo] = link.isVideo
    this[Links.sourceType] = link.sourceType
    this[Links.status] = link.status
    this[Links.lastAiJobId] = link.lastAiJobId
    this[Links.favoriteAt] =
        link.favoriteAt
            ?.toJavaInstant()
    this[Links.forgottenExcludedAt] =
        link.forgottenExcludedAt
            ?.toJavaInstant()
}

fun UpdateBuilder<*>.fromDomainForInsert(link: Link) {
    fromDomain(link)
    link.createdAt
        ?.let { this[Links.createdAt] = it.toJavaInstant() }
    link.updatedAt
        ?.let { this[Links.updatedAt] = it.toJavaInstant() }
}

fun UpdateBuilder<*>.refreshUpdatedAt() {
    this[Links.updatedAt] =
        Clock.System
            .now()
            .toJavaInstant()
}

private fun Link.searchText(): String =
    listOf(
        title,
        url,
        tags.joinToString(" "),
        summary.orEmpty(),
        memo.orEmpty(),
    ).joinToString(" ")

fun searchTextExpression(
    title: Expression<*>,
    url: Expression<*>,
    tags: Expression<*>,
    summary: Expression<*>,
    memo: Expression<*>,
): Expression<String> = concat(separator = " ", expr = listOf(title, url, tags, summary, memo))
