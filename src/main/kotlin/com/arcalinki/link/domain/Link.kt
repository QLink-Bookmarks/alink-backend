package com.arcalinki.link.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.error.requireNotOver
import com.arcalinki.common.error.requireTrue
import com.arcalinki.common.text.hasSchemeIn
import java.net.URI
import kotlin.time.Clock
import kotlin.time.Instant

private const val MAX_TITLE_LENGTH = 300
private val WEB_PROTOCOL = setOf("http", "https")

class Link(
    val id: Long? = null,
    val ownerId: Long,
    val folderId: Long? = null,
    val url: String,
    val title: String,
    val summary: String? = null,
    val memo: String? = null,
    tags: List<String>,
    val thumbnailUrl: String? = null,
    val faviconUrl: String? = null,
    val isVideo: Boolean = false,
    val sourceType: SourceType,
    val status: LinkStatus = LinkStatus.C,
    val lastAiJobId: Long? = null,
    val favoriteAt: Instant? = null,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
    val turnsPublicAt: Instant? = null,
    val forgottenExcludedAt: Instant? = null,
) {
    val tags: List<String> = tags.distinct()

    val hasPreview: Boolean
        get() = thumbnailUrl != null || faviconUrl != null

    init {
        validateUrl(url)
        validateTitle(title)

        // TODO: summary, memo, tag도 검증 필요할지?
    }

    fun isOwnedBy(userId: Long): Boolean = ownerId == userId

    fun hasUrl(url: String): Boolean = this.url == url

    fun hasFolderChangedSince(startedFolderId: Long?): Boolean = folderId != startedFolderId

    fun publishedAtIn(folderIsPublic: Boolean): Instant? = turnsPublicAt.takeIf { folderId != null && folderIsPublic }

    fun isPublishedIn(folderIsPublic: Boolean): Boolean = publishedAtIn(folderIsPublic) != null

    fun resolveUpdatedVisibility(
        sourceIsPublic: Boolean,
        targetIsPublic: Boolean,
        isPublic: Boolean?,
        now: Instant,
    ): Instant? =
        when (isPublic) {
            true -> {
                targetIsPublic.requireTrue(ErrorCode.LINK_PUBLIC_FOLDER_REQUIRED)
                publishedAtIn(sourceIsPublic) ?: now
            }

            false -> {
                null
            }

            null -> {
                publishedAtIn(sourceIsPublic && targetIsPublic)
            }
        }

    fun validateOwner(ownerId: Long) {
        if (this.ownerId != ownerId) {
            throw BusinessException(ErrorCode.LINK_DIFFERENT_OWNER)
        }
    }

    fun update(
        folderId: Long?,
        url: String,
        title: String,
        summary: String?,
        memo: String?,
        tags: List<String>,
        thumbnailUrl: String?,
        sourceType: SourceType,
        previewPublicBaseUrl: String,
        previewEnvironment: String,
        favoriteAt: Instant? = this.favoriteAt,
        faviconUrl: String? = this.faviconUrl,
        isVideo: Boolean = this.isVideo,
        turnsPublicAt: Instant? =
            this.turnsPublicAt
                .takeIf { folderId == this.folderId },
    ): Link {
        if (thumbnailUrl != this.thumbnailUrl && thumbnailUrl != null) {
            validatePreviewUrl(
                value = thumbnailUrl,
                publicBaseUrl = previewPublicBaseUrl,
                environment = previewEnvironment,
                errorCode = ErrorCode.LINK_THUMBNAIL_URL_NOT_ALLOWED,
            )
        }
        if (faviconUrl != this.faviconUrl && faviconUrl != null) {
            validatePreviewUrl(
                value = faviconUrl,
                publicBaseUrl = previewPublicBaseUrl,
                environment = previewEnvironment,
                errorCode = ErrorCode.LINK_FAVICON_URL_NOT_ALLOWED,
            )
        }

        return Link(
            id = id,
            ownerId = ownerId,
            folderId = folderId,
            url = url,
            title = title,
            summary = summary,
            memo = memo,
            tags = tags,
            thumbnailUrl = thumbnailUrl,
            faviconUrl = faviconUrl,
            isVideo = isVideo,
            sourceType = sourceType,
            status = status,
            lastAiJobId = lastAiJobId,
            favoriteAt = favoriteAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
            turnsPublicAt = turnsPublicAt,
            forgottenExcludedAt = forgottenExcludedAt,
        )
    }

    fun patch(
        folderId: Long?,
        title: String?,
        memo: String?,
        tags: List<String>?,
        targetIsPublic: Boolean,
        previewPublicBaseUrl: String,
        previewEnvironment: String,
    ): Link {
        val updatedMemo =
            when (memo) {
                null -> this.memo
                "" -> null
                else -> memo
            }

        return update(
            folderId = folderId,
            url = url,
            title = title ?: this.title,
            summary = summary,
            memo = updatedMemo,
            tags = tags ?: this.tags,
            thumbnailUrl = thumbnailUrl,
            sourceType = sourceType,
            previewPublicBaseUrl = previewPublicBaseUrl,
            previewEnvironment = previewEnvironment,
            turnsPublicAt = publishedAtIn(targetIsPublic),
        )
    }

    fun hasSamePatchFieldsAs(other: Link): Boolean =
        folderId == other.folderId &&
            title == other.title &&
            memo == other.memo &&
            tags == other.tags &&
            turnsPublicAt == other.turnsPublicAt

    fun addToFolder(
        newOwnerId: Long,
        folderId: Long?,
        turnsPublicAt: Instant? = null,
    ): Link =
        Link(
            ownerId = newOwnerId,
            folderId = folderId,
            url = url,
            title = title,
            summary = summary,
            memo = null,
            tags = tags,
            thumbnailUrl = thumbnailUrl,
            faviconUrl = faviconUrl,
            isVideo = isVideo,
            sourceType = SourceType.COPY,
            status = LinkStatus.C,
            turnsPublicAt = turnsPublicAt,
        )

    fun changeFavorite(
        isFavorite: Boolean?,
        now: Instant =
            Clock.System
                .now(),
    ): Link? =
        when (isFavorite) {
            null -> {
                null
            }

            else -> {
                Link(
                    id = id,
                    ownerId = ownerId,
                    folderId = folderId,
                    url = url,
                    title = title,
                    summary = summary,
                    memo = memo,
                    tags = tags,
                    thumbnailUrl = thumbnailUrl,
                    faviconUrl = faviconUrl,
                    isVideo = isVideo,
                    sourceType = sourceType,
                    status = status,
                    lastAiJobId = lastAiJobId,
                    favoriteAt = resolveFavoriteAt(isFavorite, now),
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                    turnsPublicAt = turnsPublicAt,
                    forgottenExcludedAt = forgottenExcludedAt,
                )
            }
        }

    fun changeForgottenExclusion(
        isExcluded: Boolean,
        now: Instant,
    ): Link? {
        if (isExcluded == (forgottenExcludedAt != null)) return null

        return Link(
            id = id,
            ownerId = ownerId,
            folderId = folderId,
            url = url,
            title = title,
            summary = summary,
            memo = memo,
            tags = tags,
            thumbnailUrl = thumbnailUrl,
            faviconUrl = faviconUrl,
            isVideo = isVideo,
            sourceType = sourceType,
            status = status,
            lastAiJobId = lastAiJobId,
            favoriteAt = favoriteAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
            turnsPublicAt = turnsPublicAt,
            forgottenExcludedAt = now.takeIf { isExcluded },
        )
    }

    fun isEditedFrom(
        url: String,
        title: String,
    ): Boolean = this.url != url || this.title != title

    fun hasUserContent(): Boolean = !memo.isNullOrEmpty() || tags.isNotEmpty()

    fun fillPreview(
        thumbnailUrl: String?,
        faviconUrl: String?,
        isVideo: Boolean,
    ): Link =
        when {
            hasPreview -> {
                this
            }

            else -> {
                Link(
                    id = id,
                    ownerId = ownerId,
                    folderId = folderId,
                    url = url,
                    title = title,
                    summary = summary,
                    memo = memo,
                    tags = tags,
                    thumbnailUrl = thumbnailUrl,
                    faviconUrl = faviconUrl,
                    isVideo = isVideo,
                    sourceType = sourceType,
                    status = status,
                    lastAiJobId = lastAiJobId,
                    favoriteAt = favoriteAt,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                    turnsPublicAt = turnsPublicAt,
                    forgottenExcludedAt = forgottenExcludedAt,
                )
            }
        }

    fun failAiSummary(jobId: Long): Link =
        copyAiStatus(
            status = LinkStatus.F,
            lastAiJobId = jobId,
            title =
                if (title == pendingAiTitle(url)) {
                    aiPlaceholderTitle(url = url, statusText = "실패")
                } else {
                    title
                },
        )

    fun copyAiStatus(
        status: LinkStatus,
        lastAiJobId: Long?,
        title: String = this.title,
    ): Link =
        Link(
            id = id,
            ownerId = ownerId,
            folderId = folderId,
            url = url,
            title = title,
            summary = summary,
            memo = memo,
            tags = tags,
            thumbnailUrl = thumbnailUrl,
            faviconUrl = faviconUrl,
            isVideo = isVideo,
            sourceType = sourceType,
            status = status,
            lastAiJobId = lastAiJobId,
            favoriteAt = favoriteAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
            turnsPublicAt = turnsPublicAt,
            forgottenExcludedAt = forgottenExcludedAt,
        )

    private fun resolveFavoriteAt(
        isFavorite: Boolean,
        now: Instant,
    ): Instant? =
        when {
            !isFavorite -> null
            else -> favoriteAt ?: now
        }

    private fun validateUrl(url: String) {
        url
            .isNotBlank()
            .requireTrue(ErrorCode.LINK_URL_BLANK)

        val uri =
            runCatching { URI(url.trim()) }.getOrElse { e ->
                throw BusinessException(
                    ErrorCode.LINK_URL_WRONG_FORMAT,
                    e,
                )
            }

        uri.host
            .isNullOrBlank()
            .requireFalse(ErrorCode.LINK_URL_WRONG_HOST)
        uri
            .hasSchemeIn(WEB_PROTOCOL)
            .requireTrue(ErrorCode.LINK_URL_NOT_HTTP)
    }

    private fun validateTitle(title: String) {
        title
            .isNotBlank()
            .requireTrue(ErrorCode.LINK_TITLE_BLANK)
        title.requireNotOver(MAX_TITLE_LENGTH, ErrorCode.LINK_TITLE_OVER_MAX)
    }

    companion object {
        fun pendingAiTitle(url: String): String = aiPlaceholderTitle(url = url, statusText = "대기 중")

        private fun aiPlaceholderTitle(
            url: String,
            statusText: String,
        ): String {
            val host =
                runCatching { URI(url).host }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: url

            return "AI 생성 $statusText - $host"
        }

        fun resolveNewVisibility(
            folderIsPublic: Boolean,
            isPublic: Boolean?,
            now: Instant,
        ): Instant? {
            if (isPublic == true) folderIsPublic.requireTrue(ErrorCode.LINK_PUBLIC_FOLDER_REQUIRED)
            return now.takeIf { folderIsPublic && isPublic != false }
        }

        fun createGuide(
            ownerId: Long,
            folderId: Long,
            url: String,
            title: String,
            tags: List<String>,
            thumbnailUrl: String?,
            faviconUrl: String?,
            isVideo: Boolean,
            now: Instant,
        ): Link =
            Link(
                ownerId = ownerId,
                folderId = folderId,
                url = url,
                title = title,
                tags = tags,
                thumbnailUrl = thumbnailUrl,
                faviconUrl = faviconUrl,
                isVideo = isVideo,
                sourceType = SourceType.INPUT,
                status = LinkStatus.C,
                createdAt = now,
                updatedAt = now,
            )

        fun createFromRequest(
            ownerId: Long,
            folderId: Long?,
            url: String,
            title: String,
            summary: String?,
            memo: String?,
            tags: List<String>,
            thumbnailUrl: String?,
            faviconUrl: String?,
            isVideo: Boolean,
            sourceType: SourceType,
            status: LinkStatus,
            previewPublicBaseUrl: String,
            previewEnvironment: String,
            turnsPublicAt: Instant? = null,
        ): Link {
            (sourceType != SourceType.IMPORT).requireTrue(ErrorCode.LINK_SOURCE_TYPE_NOT_ALLOWED)
            thumbnailUrl?.let {
                validatePreviewUrl(
                    value = it,
                    publicBaseUrl = previewPublicBaseUrl,
                    environment = previewEnvironment,
                    errorCode = ErrorCode.LINK_THUMBNAIL_URL_NOT_ALLOWED,
                )
            }
            faviconUrl?.let {
                validatePreviewUrl(
                    value = it,
                    publicBaseUrl = previewPublicBaseUrl,
                    environment = previewEnvironment,
                    errorCode = ErrorCode.LINK_FAVICON_URL_NOT_ALLOWED,
                )
            }
            return Link(
                ownerId = ownerId,
                folderId = folderId,
                url = url,
                title = title,
                summary = summary,
                memo = memo,
                tags = tags,
                thumbnailUrl = thumbnailUrl,
                faviconUrl = faviconUrl,
                isVideo = isVideo,
                sourceType = sourceType,
                status = status,
                turnsPublicAt = turnsPublicAt,
            )
        }

        fun createImported(
            ownerId: Long,
            folderId: Long?,
            url: String,
            title: String,
            createdAt: Instant,
            turnsPublicAt: Instant? = null,
        ): Link =
            Link(
                ownerId = ownerId,
                folderId = folderId,
                url = url,
                title = title,
                tags = emptyList(),
                sourceType = SourceType.IMPORT,
                status = LinkStatus.C,
                createdAt = createdAt,
                updatedAt = createdAt,
                turnsPublicAt = turnsPublicAt,
            )

        private fun validatePreviewUrl(
            value: String,
            publicBaseUrl: String,
            environment: String,
            errorCode: ErrorCode,
        ) {
            val candidate = runCatching { URI(value) }.getOrNull()
            val base = URI(publicBaseUrl)
            val filename =
                candidate
                    ?.rawPath
                    ?.removePrefix("/")
            val previewPrefix = "$environment-preview-"
            val faviconPrefix = "$environment-favicon-"
            val hasAllowedPrefix =
                (filename?.startsWith(previewPrefix) == true && filename.length > previewPrefix.length) ||
                    (filename?.startsWith(faviconPrefix) == true && filename.length > faviconPrefix.length)
            val valid =
                candidate != null &&
                    candidate.scheme
                        .equals(base.scheme, ignoreCase = true) &&
                    candidate.host
                        .equals(base.host, ignoreCase = true) &&
                    candidate.port == base.port &&
                    candidate.userInfo == null &&
                    candidate.rawQuery == null &&
                    candidate.rawFragment == null &&
                    candidate.rawPath
                        ?.startsWith("/") == true &&
                    filename != null &&
                    '/' !in filename &&
                    !filename.contains(Regex("(?i)%2f|%5c")) &&
                    hasAllowedPrefix
            if (!valid) throw BusinessException(errorCode)
        }
    }
}
