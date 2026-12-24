@file:Suppress("ktlint:standard:filename")
@file:OptIn(ExperimentalSerializationApi::class)

package com.arcalinki.link.dto

import com.arcalinki.action.dto.LinkDetailActionQuery
import com.arcalinki.ai.domain.AiFailureReason
import com.arcalinki.link.domain.LinkAccess
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.domain.MatchedField
import com.arcalinki.link.domain.SourceType
import io.github.smiley4.schemakenerator.core.annotations.Deprecated
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class CreateLinkResponse(
    val id: Long,
)

@Serializable
data class CopyLinkResponse(
    val id: Long,
)

@Serializable
data class GetLinkDetailResponse(
    val id: Long,
    val url: String,
    val title: String,
    val thumbnailUrl: String?,
    val faviconUrl: String?,
    val isVideo: Boolean,
    val summary: String?,
    val tags: List<String>,
    val memo: String?,
    val sourceType: SourceType,
    val status: LinkStatus,
    val createdAt: Instant,
    val folderId: Long?,
    val folderName: String?,
    val folderEmoji: String?,
    val actions: List<LinkDetailActionQuery>,
    val workModel: String?,
    val aiFailure: AiFailureResponse?,
    val isFavorite: Boolean,
    val content: LinkContentResponse?,
    val isPublic: Boolean,
    val isOwner: Boolean,
    val access: LinkAccess,
) {
    @Deprecated
    @EncodeDefault
    @SerialName("todos")
    val legacyActions = actions
}

@Serializable
data class AiFailureResponse(
    val reason: AiFailureReason,
    val providerId: Long?,
) {
    companion object {
        fun of(
            status: LinkStatus,
            reason: AiFailureReason?,
            providerId: Long?,
        ): AiFailureResponse? =
            if (status == LinkStatus.F) {
                AiFailureResponse(
                    reason =
                        reason
                            ?: AiFailureReason.LEGACY,
                    providerId = providerId,
                )
            } else {
                null
            }
    }
}

@Serializable
data class LinkContentResponse(
    val excerpt: String?,
    val isPending: Boolean,
)

@Serializable
data class GetLinkVersionResponse(
    val version: String,
)

@Serializable
data class GetLinksContentResponse(
    val id: Long,
    val folderId: Long?,
    val folderName: String?,
    val folderEmoji: String?,
    val url: String,
    val title: String,
    val thumbnailUrl: String?,
    val faviconUrl: String?,
    val isVideo: Boolean,
    val status: LinkStatus,
    val tags: List<String>,
    val createdAt: Instant,
    val recentViewCount: Int,
    val lastViewedAt: Instant?,
    val workModel: String?,
    val aiFailure: AiFailureResponse?,
    val actionCounts: ActionCountsResponse,
    val isFavorite: Boolean,
    val contentExcerpt: String?,
    val matchedFields: List<MatchedField>,
    val contentSnippet: SnippetResponse?,
    val isPublic: Boolean,
) {
    @Deprecated
    @EncodeDefault
    @SerialName("todoCounts")
    val legacyActionCounts = actionCounts
}

@Serializable
data class SnippetResponse(
    val text: String,
    val highlights: List<HighlightRange>,
)

@Serializable
data class HighlightRange(
    val start: Int,
    val end: Int,
)

@Serializable
data class ActionCountsResponse(
    val open: Int,
    val dueSoon: Int,
    val overdue: Int,
    val completed: Int,
)

@Serializable
data class UpdateLinkResponse(
    val folderId: Long?,
    val url: String,
    val title: String,
    val summary: String?,
    val memo: String?,
    val tags: List<String>,
    val thumbnailUrl: String?,
    val sourceType: SourceType,
    val isPublic: Boolean,
)

@Serializable
data class LinkPrivacyResponse(
    val isPublic: Boolean,
)

@Serializable
data class PublicFolderLinkResponse(
    val id: Long,
    val title: String,
    val url: String,
    val thumbnailUrl: String?,
    val faviconUrl: String?,
    val isVideo: Boolean,
    val contentExcerpt: String?,
)

@Serializable
data class PublicLinkDetailResponse(
    val id: Long,
    val folderId: Long,
    val title: String,
    val url: String,
    val folderName: String,
    val folderEmoji: String?,
    val thumbnailUrl: String?,
    val faviconUrl: String?,
    val isVideo: Boolean,
    val content: PublicLinkContentResponse,
    val actions: List<LinkDetailActionQuery>?,
    val access: LinkAccess,
) {
    @Deprecated
    @EncodeDefault
    @SerialName("todos")
    val legacyActions = actions
}

@Serializable
data class PublicLinkContentResponse(
    val excerpt: String?,
)
