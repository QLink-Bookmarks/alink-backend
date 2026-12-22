package com.arcalinki.ai.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.ai.domain.AiJob
import com.arcalinki.ai.domain.PromptSpecType
import com.arcalinki.ai.domain.service.AiModelAvailabilityDomainService
import com.arcalinki.ai.dto.AiSummaryActionRequest
import com.arcalinki.ai.dto.AiSummaryRequest
import com.arcalinki.ai.dto.AiSummaryResponse
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.PromptSpecOutputFieldRepository
import com.arcalinki.ai.repository.PromptSpecRepository
import com.arcalinki.ai.repository.PromptVariableRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.ai.worker.AiSummaryDispatcher
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.folder.service.FolderAccessValidator
import com.arcalinki.image.service.PreviewImageUrlResolver
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.domain.SourceType
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.worker.LinkPreviewFillSignal
import com.arcalinki.linkcontent.domain.ContentPriority
import com.arcalinki.linkcontent.domain.LinkContent
import com.arcalinki.linkcontent.domain.service.LinkContentPlanDomainService
import com.arcalinki.linkcontent.repository.LinkContentRepository
import com.arcalinki.linkcontent.worker.LinkContentSignal
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.user.repository.UserRepository
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URI
import kotlin.time.Clock
import kotlin.time.Instant

class UpdateLinkAiSummaryService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val folderRepository: FolderRepository,
    private val folderAccessValidator: FolderAccessValidator,
    private val linkRepository: LinkRepository,
    private val userProviderRepository: UserProviderRepository,
    private val availableModelRepository: AvailableModelRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val aiJobRepository: AiJobRepository,
    private val promptSpecRepository: PromptSpecRepository,
    private val promptVariableRepository: PromptVariableRepository,
    private val promptSpecOutputFieldRepository: PromptSpecOutputFieldRepository,
    private val dispatcher: AiSummaryDispatcher,
    private val urlResolver: PreviewImageUrlResolver,
    private val linkContentRepository: LinkContentRepository,
    private val linkContentSignal: LinkContentSignal,
    private val linkPreviewFillSignal: LinkPreviewFillSignal,
    private val actionRepository: ActionRepository,
    private val scheduleActionNotificationService: ScheduleActionNotificationService,
) {
    suspend fun updateLinkAiSummary(
        loginId: Long,
        request: AiSummaryRequest,
    ): AiSummaryResponse {
        val result =
            tx.required {
                (
                    request.id != null && (
                        request.memo != null ||
                            !request.actions
                                .isNullOrEmpty()
                    )
                ).requireFalse(ErrorCode.LINK_AI_EXISTING_LINK_CONTENT_NOT_ALLOWED)
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)

                val userProvider =
                    userProviderRepository
                        .findById(request.userProviderId)
                        ?.also { it.validateAccessibleBy(loginId) }
                        ?: throw BusinessException(ErrorCode.AI_USER_PROVIDER_NOT_FOUND)
                val requestModel =
                    availableModelRepository
                        .findById(request.modelId)
                        ?.takeIf { it.providerId == userProvider.providerId }
                        ?: throw BusinessException(ErrorCode.AI_MODEL_NOT_FOUND)
                val provider =
                    aiProviderRepository.findById(userProvider.providerId)
                        ?: throw BusinessException(ErrorCode.AI_PROVIDER_NOT_FOUND)
                AiModelAvailabilityDomainService.validateUsable(provider = provider, model = requestModel)
                val providerId = userProvider.providerId
                val systemPrompt =
                    promptSpecRepository.findByProviderIdAndType(providerId = providerId, type = PromptSpecType.SYSTEM)
                        ?: throw BusinessException(ErrorCode.AI_PROMPT_SPEC_NOT_CONFIGURED)
                val userPrompt =
                    promptSpecRepository.findByProviderIdAndType(providerId = providerId, type = PromptSpecType.USER)
                        ?: throw BusinessException(ErrorCode.AI_PROMPT_SPEC_NOT_CONFIGURED)
                val variables = promptVariableRepository.findByProviderId(providerId)
                val commonVariables = promptVariableRepository.findCommonVariables()
                val outputFields = promptSpecOutputFieldRepository.findByProviderId(providerId)
                val fixedFolder =
                    request.folderId?.let {
                        val locked =
                            folderRepository
                                .findAllByIdsForKeyShare(listOf(it))
                                .singleOrNull()
                        folderAccessValidator.validateWritable(locked, loginId)
                    }
                val now =
                    Clock.System
                        .now()
                val link =
                    request.id
                        ?.let { linkId ->
                            linkRepository
                                .findByIdForUpdate(linkId)
                                ?.also { it.validateOwner(loginId) }
                                ?: throw BusinessException(ErrorCode.LINK_NOT_FOUND)
                        }?.let {
                            linkRepository
                                .update(
                                    it
                                        .update(
                                            folderId = fixedFolder?.id ?: it.folderId,
                                            url = request.url,
                                            title = request.title ?: it.title,
                                            summary = it.summary,
                                            memo = it.memo,
                                            tags = it.tags,
                                            thumbnailUrl = request.thumbnailUrl,
                                            sourceType = it.sourceType,
                                            faviconUrl = request.faviconUrl,
                                            isVideo = request.isVideo,
                                            previewPublicBaseUrl = urlResolver.publicBaseUrl,
                                            previewEnvironment = urlResolver.environment,
                                            turnsPublicAt = it.publishedAtIn(fixedFolder?.isPublished != false),
                                        ),
                                ).also { resetContentForUrlChange(savedLink = it, now = now) }
                        } ?: createAiPendingLink(loginId = loginId, request = request, folder = fixedFolder, now = now)
                        .also { createContent(link = it, now = now) }
                val createdActions =
                    request.actions.orEmpty().map { actionRequest ->
                        actionRepository.insert(
                            actionRequest.toAction(
                                linkId = link.id!!,
                                ownerId = loginId,
                                now = now,
                            ),
                        )
                    }
                val fixedFolderId = fixedFolder?.id
                val foldersJson = if (fixedFolderId == null) findPromptFoldersJson(loginId) else ""

                val createdJob =
                    aiJobRepository.insert(
                        AiJob(
                            linkId = link.id!!,
                            userProviderId = userProvider.id!!,
                            requestModelId = requestModel.id!!,
                            requestedUrl = request.url,
                            prompt =
                                userPrompt.renderSummary(
                                    variables = variables,
                                    commonVariables = commonVariables,
                                    linkId = link.id,
                                    url = request.url,
                                    fixedTitle = request.title,
                                    fixedFolderId = fixedFolderId,
                                    foldersJson = foldersJson,
                                    generateAction = request.generateAction,
                                ),
                            fixedFolderId = fixedFolderId,
                            systemPrompt =
                                systemPrompt.render(
                                    variables = variables,
                                    commonVariables = commonVariables,
                                ),
                            outputSchema = provider.renderOutputSchema(outputFields),
                            hasRequestedTitle = request.title != null,
                        ),
                    )

                linkRepository.updateAiStatus(linkId = link.id, status = LinkStatus.G, lastAiJobId = createdJob.id!!)

                UpdateLinkAiSummaryResult(
                    job = createdJob,
                    createdActions = createdActions,
                    previewFillLinkId =
                        link.id
                            .takeUnless { request.id != null || link.hasPreview },
                )
            }

        linkContentSignal.wake()
        result.previewFillLinkId
            ?.let(linkPreviewFillSignal::wake)
        dispatcher.dispatch(result.job.id!!)
        result.createdActions
            .forEach { scheduleActionNotificationService.createForAction(it) }

        return AiSummaryResponse(id = result.job.linkId)
    }

    private data class UpdateLinkAiSummaryResult(
        val job: AiJob,
        val createdActions: List<Action>,
        val previewFillLinkId: Long?,
    )

    private fun AiSummaryActionRequest.toAction(
        linkId: Long,
        ownerId: Long,
        now: Instant,
    ): Action =
        Action.create(
            linkId = linkId,
            ownerId = ownerId,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            repeatTimezone = repeatTimezone,
            now = now,
        )

    private suspend fun createContent(
        link: Link,
        now: Instant,
    ) {
        linkContentRepository.insertAll(
            listOf(
                LinkContent.create(
                    linkId = link.id!!,
                    sourceUrl = link.url,
                    priority = ContentPriority.INTERACTIVE,
                    now = now,
                ),
            ),
        )
    }

    private suspend fun resetContentForUrlChange(
        savedLink: Link,
        now: Instant,
    ) {
        LinkContentPlanDomainService
            .forUrlChange(
                current = linkContentRepository.findByLinkId(savedLink.id!!),
                savedLink = savedLink,
                now = now,
            )?.let { linkContentRepository.upsertForLink(it) }
    }

    private suspend fun createAiPendingLink(
        loginId: Long,
        request: AiSummaryRequest,
        folder: Folder?,
        now: Instant,
    ): Link =
        linkRepository.insert(
            Link.createFromRequest(
                ownerId = loginId,
                folderId = folder?.id,
                url = request.url,
                title = request.title ?: pendingTitle(request.url),
                tags = emptyList(),
                summary = null,
                memo = request.memo,
                thumbnailUrl = request.thumbnailUrl,
                faviconUrl = request.faviconUrl,
                isVideo = request.isVideo,
                sourceType = SourceType.INPUT,
                status = LinkStatus.G,
                previewPublicBaseUrl = urlResolver.publicBaseUrl,
                previewEnvironment = urlResolver.environment,
                turnsPublicAt =
                    Link.resolveNewVisibility(
                        folderIsPublic = folder?.isPublished == true,
                        isPublic = null,
                        now = now,
                    ),
            ),
        )

    private fun pendingTitle(url: String): String {
        val host =
            runCatching { URI(url).host }
                .getOrNull()
                ?.takeIf { it.isNotBlank() } ?: url

        return "AI 생성 대기 중 - $host"
    }

    private suspend fun findPromptFoldersJson(ownerId: Long): String =
        buildJsonArray {
            add(
                buildJsonObject {
                    put("id", JsonNull)
                    put("title", "미분류")
                },
            )
            folderRepository.findAllByOwnerId(ownerId).forEach { folder ->
                add(
                    buildJsonObject {
                        put("id", folder.id)
                        put("title", folder.name)
                    },
                )
            }
        }.toString()
}
