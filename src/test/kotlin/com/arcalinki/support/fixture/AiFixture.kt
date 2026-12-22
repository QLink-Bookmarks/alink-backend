package com.arcalinki.support.fixture

import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.ai.domain.AiJob
import com.arcalinki.ai.domain.AiJobStatus
import com.arcalinki.ai.domain.AiProvider
import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.domain.AvailableModel
import com.arcalinki.ai.domain.DailyUsage
import com.arcalinki.ai.domain.UserProvider
import com.arcalinki.ai.dto.AiSummaryAction
import com.arcalinki.ai.dto.AiSummaryActionRequest
import com.arcalinki.ai.dto.AiSummaryClientResponse
import com.arcalinki.ai.dto.AiSummaryCompletion
import com.arcalinki.ai.dto.AiSummarySnapshot
import com.arcalinki.auth.domain.Role
import com.arcalinki.link.domain.Link
import java.time.LocalDate
import kotlin.random.Random
import kotlin.time.Instant

object AiFixture {
    fun createUserProviderOf(
        userId: Long,
        providerId: Long,
    ): UserProvider =
        UserProvider(userId = userId, providerId = providerId, apiKey = RandomFixture.randomFixedSentence(40))

    fun createSharedUserProviderOf(
        userId: Long,
        providerId: Long,
    ): UserProvider =
        UserProvider(
            userId = userId,
            providerId = providerId,
            userRole = Role.SUPER_ADMIN,
            apiKey = RandomFixture.randomFixedSentence(40),
        )

    fun createDailyUsageOf(
        userProviderId: Long,
        modelId: Long,
        usageDate: LocalDate =
            RandomFixture
                .randomDateTime()
                .toLocalDate(),
        requests: Int = RandomFixture.randomInt(1, 100),
        tokens: Int = RandomFixture.randomInt(1, 1000),
    ): DailyUsage =
        DailyUsage(
            userProviderId = userProviderId,
            modelId = modelId,
            usageDate = usageDate,
            requests = requests,
            tokens = tokens,
        )

    fun createRandomValidAiProvider(
        type: AiProviderType = randomAiProviderType(),
        isActive: Boolean = true,
        id: Long? = null,
    ): AiProvider =
        AiProvider(
            id = id,
            type = type,
            activeAt =
                RandomFixture
                    .randomPastInstant()
                    .takeIf { isActive },
            baseUrl =
                when (type) {
                    AiProviderType.GEMINI -> "https://generativelanguage.googleapis.com"
                    AiProviderType.OPENAI -> "https://api.openai.com"
                    AiProviderType.CLAUDE -> "https://api.anthropic.com"
                } + "/v${RandomFixture.randomInt(1, 9)}",
        )

    fun createRandomAvailableModelOf(
        providerId: Long,
        isActive: Boolean = true,
        id: Long? = null,
        priority: Int = RandomFixture.randomInt(1, 100),
        model: String = "model-${RandomFixture.randomId()}",
    ): AvailableModel =
        AvailableModel(
            id = id,
            activeAt =
                RandomFixture
                    .randomPastInstant()
                    .takeIf { isActive },
            providerId = providerId,
            model = model,
            priority = priority,
            rpdLimit = RandomFixture.randomInt(1, 1000),
            tpdLimit = RandomFixture.randomInt(1, 10_000_000),
        )

    fun createAiJobWith(
        requestedAt: Instant,
        status: AiJobStatus = AiJobStatus.P,
        startedAt: Instant? = null,
    ): AiJob =
        AiJob(
            id = RandomFixture.randomId(),
            linkId = RandomFixture.randomId(),
            userProviderId = RandomFixture.randomId(),
            requestModelId = RandomFixture.randomId(),
            requestedUrl = RandomFixture.randomUrl(),
            prompt = RandomFixture.randomSentenceWithMax(1000),
            status = status,
            requestedAt = requestedAt,
            startedAt = startedAt,
        )

    fun createPendingAiJobOf(
        link: Link,
        userProviderId: Long,
        modelId: Long,
        startedAt: Instant? = RandomFixture.randomPastInstant(),
        hasRequestedTitle: Boolean = false,
    ): AiJob =
        AiJob(
            linkId = link.id!!,
            userProviderId = userProviderId,
            requestModelId = modelId,
            requestedUrl = link.url,
            prompt = RandomFixture.randomSentenceWithMax(1000),
            startedAt = startedAt,
            hasRequestedTitle = hasRequestedTitle,
        )

    fun createAiSummaryCompletionOf(
        job: AiJob,
        link: Link,
        candidateFolderId: Long?,
    ): AiSummaryCompletion =
        AiSummaryCompletion(
            snapshot =
                AiSummarySnapshot(
                    jobId = job.id!!,
                    linkId = link.id!!,
                    folderId = link.folderId,
                ),
            responseModelId = job.requestModelId,
            candidateFolderId = candidateFolderId,
            response =
                AiSummaryClientResponse.Success(
                    linkId = link.id,
                    folderId = candidateFolderId,
                    rawResponse = RandomFixture.randomSentenceWithMax(1000),
                    title = RandomFixture.randomSentenceWithMax(100),
                    summary = RandomFixture.randomSentenceWithMax(500),
                    tags = listOf(RandomFixture.randomSentenceWithMax(10)),
                    actions =
                        listOf(
                            AiSummaryAction(
                                title = RandomFixture.randomSentenceWithMax(50),
                                reminderAt = RandomFixture.randomFutureInstantAfterTomorrow(),
                            ),
                        ),
                    usedTokens = RandomFixture.randomInt(1, 1000),
                ),
        )

    fun createAiSummaryActionRequest(
        title: String = RandomFixture.randomSentenceWithMax(50),
        reminderAt: Instant? = RandomFixture.randomFutureInstantAfterTomorrow(),
        repeatUntil: Instant? = null,
        repeatDays: List<RepeatDay>? = null,
        repeatTime: String? = null,
        repeatTimezone: String? = null,
    ): AiSummaryActionRequest =
        AiSummaryActionRequest(
            title = title,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            repeatTimezone = repeatTimezone,
        )

    private fun randomAiProviderType(): AiProviderType =
        AiProviderType.entries[Random.nextInt(AiProviderType.entries.size)]
}

fun AiProvider.copyForTestActive(isActive: Boolean): AiProvider =
    AiProvider(
        id = id,
        type = type,
        baseUrl = baseUrl,
        activeAt =
            RandomFixture
                .randomPastInstant()
                .takeIf { isActive },
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

fun AvailableModel.copyForTestActive(isActive: Boolean): AvailableModel =
    AvailableModel(
        id = id,
        providerId = providerId,
        model = model,
        priority = priority,
        rpdLimit = rpdLimit,
        tpdLimit = tpdLimit,
        activeAt =
            RandomFixture
                .randomPastInstant()
                .takeIf { isActive },
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
