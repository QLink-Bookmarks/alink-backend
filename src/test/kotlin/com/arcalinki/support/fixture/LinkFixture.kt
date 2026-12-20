package com.arcalinki.support.fixture

import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.image.service.PreviewImageUrlResolver
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.domain.SourceType
import com.arcalinki.link.dto.CreateLinkActionRequest
import com.arcalinki.link.dto.CreateLinkRequest
import com.arcalinki.link.dto.PatchLinkActionRequest
import com.arcalinki.link.dto.PatchLinkRequest
import com.arcalinki.link.dto.UpdateLinkRequest
import kotlin.random.Random
import kotlin.time.Instant

object LinkFixture {
    private fun randomDistinctTags(): List<String> =
        RandomFixture
            .randomSentenceList()
            .distinct()

    fun createRandomLinkOf(
        ownerId: Long,
        id: Long = RandomFixture.randomId(),
        folderId: Long? = null,
        url: String = RandomFixture.randomUrl(),
        title: String = RandomFixture.randomSentenceWithMax(300),
        summary: String? = RandomFixture.randomSentenceWithMax(1000),
        memo: String? = null,
        tags: List<String> = randomDistinctTags(),
        thumbnailUrl: String? = RandomFixture.randomUrl(),
        faviconUrl: String? = null,
        isVideo: Boolean = false,
        sourceType: SourceType = SourceType.entries[Random.nextInt(SourceType.entries.size)],
        status: LinkStatus = LinkStatus.C,
        lastAiJobId: Long? = null,
        favoriteAt: Instant? = null,
        createdAt: Instant? = null,
        isPublic: Boolean = false,
        turnsPublicAt: Instant? = if (isPublic) RandomFixture.randomPastInstant() else null,
        forgottenExcludedAt: Instant? = null,
    ): Link =
        Link(
            id = id,
            ownerId = ownerId,
            folderId = folderId,
            url = url,
            title = title,
            summary = summary,
            memo = memo,
            thumbnailUrl = thumbnailUrl,
            faviconUrl = faviconUrl,
            isVideo = isVideo,
            sourceType = sourceType,
            status = status,
            lastAiJobId = lastAiJobId,
            favoriteAt = favoriteAt,
            tags = tags,
            createdAt = createdAt,
            updatedAt = createdAt,
            turnsPublicAt = turnsPublicAt,
            forgottenExcludedAt = forgottenExcludedAt,
        )

    fun createValidLinkRequest(
        folderId: Long? = null,
        isPublic: Boolean? = null,
        actions: List<CreateLinkActionRequest> = emptyList(),
    ): CreateLinkRequest =
        CreateLinkRequest(
            folderId = folderId,
            isPublic = isPublic,
            url = RandomFixture.randomUrl(),
            title = RandomFixture.randomSentenceWithMax(300),
            sourceType = randomRequestSourceType(),
            tags = randomDistinctTags(),
            actions = actions,
        )

    fun createImportedLinkOf(
        ownerId: Long,
        folderId: Long? = null,
        url: String = RandomFixture.randomUrl(),
        title: String = RandomFixture.randomSentenceWithMax(300),
        createdAt: Instant = RandomFixture.randomPastInstant(),
    ): Link =
        Link(
            id = RandomFixture.randomId(),
            ownerId = ownerId,
            folderId = folderId,
            url = url,
            title = title,
            tags = emptyList(),
            sourceType = SourceType.IMPORT,
            createdAt = createdAt,
            updatedAt = createdAt,
        )

    fun randomRequestSourceType(): SourceType =
        SourceType.entries
            .filter { it != SourceType.IMPORT }
            .random()

    fun createLinkFromPreviewRequest(
        publicBaseUrl: String = RandomFixture.randomPreviewBaseUrl(),
        environment: String = RandomFixture.randomPreviewEnvironment(),
        thumbnailUrl: String? = RandomFixture.randomPreviewUrl(baseUrl = publicBaseUrl, environment = environment),
        faviconUrl: String? = null,
        isVideo: Boolean = false,
    ): Link =
        Link.createFromRequest(
            ownerId = RandomFixture.randomId(),
            folderId = null,
            url = RandomFixture.randomUrl(),
            title = RandomFixture.randomSentenceWithMax(300),
            summary = null,
            memo = null,
            tags = randomDistinctTags(),
            thumbnailUrl = thumbnailUrl,
            faviconUrl = faviconUrl,
            isVideo = isVideo,
            sourceType = SourceType.INPUT,
            status = LinkStatus.C,
            previewPublicBaseUrl = publicBaseUrl,
            previewEnvironment = environment,
        )

    fun validPreviewUrlOf(
        resolver: PreviewImageUrlResolver,
        kind: String = "preview",
    ): String =
        RandomFixture.randomPreviewUrl(
            baseUrl = resolver.publicBaseUrl,
            environment = resolver.environment,
            kind = kind,
        )

    fun createValidUpdateLinkRequest(
        folderId: Long? = null,
        thumbnailUrl: String? = null,
    ): UpdateLinkRequest =
        UpdateLinkRequest(
            folderId = folderId,
            url = RandomFixture.randomUrl(),
            title = RandomFixture.randomSentenceWithMax(300),
            summary = RandomFixture.randomSentenceWithMax(1000),
            memo = RandomFixture.randomSentenceWithMax(1000),
            tags = randomDistinctTags(),
            thumbnailUrl = thumbnailUrl,
            sourceType = SourceType.entries[Random.nextInt(SourceType.entries.size)],
        )

    fun createUpdateLinkRequestFrom(link: Link): UpdateLinkRequest =
        UpdateLinkRequest(
            folderId = link.folderId,
            url = link.url,
            title = link.title,
            summary = link.summary,
            memo = link.memo,
            tags = link.tags,
            thumbnailUrl = link.thumbnailUrl,
            faviconUrl = link.faviconUrl,
            isVideo = link.isVideo,
            sourceType = link.sourceType,
        )

    fun createPatchLinkRequest(
        folderId: Long? = null,
        memo: String? = null,
        tags: List<String>? = null,
        actions: List<PatchLinkActionRequest>? = null,
    ): PatchLinkRequest =
        PatchLinkRequest(
            folderId = folderId,
            memo = memo,
            tags = tags,
            actions = actions,
        )

    fun createPatchLinkActionRequest(
        id: Long? = null,
        title: String = RandomFixture.randomSentenceWithMax(50),
        reminderAt: Instant? = null,
        repeatUntil: Instant? = null,
        repeatDays: List<RepeatDay>? = null,
        repeatTime: String? = null,
        repeatTimezone: String? = null,
    ): PatchLinkActionRequest =
        PatchLinkActionRequest(
            id = id,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            repeatTimezone = repeatTimezone,
        )
}
