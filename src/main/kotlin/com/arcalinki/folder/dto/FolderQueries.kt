@file:Suppress("ktlint:standard:filename")

package com.arcalinki.folder.dto

import com.arcalinki.common.search.SortCursor
import com.arcalinki.folder.domain.FolderOrderKey
import com.arcalinki.foldermember.repository.table.FolderMembers
import com.arcalinki.user.repository.table.Users
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.v1.core.ResultRow
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

data class SearchFoldersQuery(
    val id: Long,
    val ownerId: Long,
    val ownerNickname: String?,
    val name: String,
    val emoji: String?,
    val sharedAt: Instant?,
    val turnsPublicAt: Instant?,
    val createdAt: Instant,
    val shareCounts: Int,
    val linkCounts: Int,
    val score: Double,
    val myLinkCounts: Int,
)

data class FolderMemberQuery(
    val userId: Long,
    val role: String,
    val userNickname: String,
    val avatarUrl: String?,
    val avatarEmoji: String?,
    val joinedAt: Instant,
)

typealias FolderSearchCursor = SortCursor<FolderOrderKey, FolderSearchCursorValue>

@Serializable
data class FolderSearchCursorValue(
    val id: Long? = null,
    val createdAt: Instant? = null,
    val name: String? = null,
    val score: Double? = null,
)

fun ResultRow.toFolderMemberQuery(): FolderMemberQuery =
    FolderMemberQuery(
        userId = this[FolderMembers.userId],
        role = this[FolderMembers.role],
        userNickname = this[Users.nickname],
        avatarUrl = this[Users.avatarUrl],
        avatarEmoji = this[Users.avatarEmoji],
        joinedAt = this[FolderMembers.joinedAt].toKotlinInstant(),
    )
