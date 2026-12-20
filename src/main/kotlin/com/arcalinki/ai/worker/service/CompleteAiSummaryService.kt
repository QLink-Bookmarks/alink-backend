package com.arcalinki.ai.worker.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.ai.domain.DailyUsage
import com.arcalinki.ai.dto.AiSummaryCompletion
import com.arcalinki.ai.dto.AiSummaryCompletionResult
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.ai.repository.DailyUsageRepository
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.image.service.PreviewImageUrlResolver
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.domain.service.LinkAiFolderDomainService
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.service.ScheduleActionNotificationService
import kotlinx.coroutines.CancellationException
import org.slf4j.Logger
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.time.Clock

class CompleteAiSummaryService(
    private val tx: TransactionRunner,
    private val aiJobRepository: AiJobRepository,
    private val dailyUsageRepository: DailyUsageRepository,
    private val folderRepository: FolderRepository,
    private val folderMemberRepository: FolderMemberRepository,
    private val linkRepository: LinkRepository,
    private val actionRepository: ActionRepository,
    private val scheduleActionNotificationService: ScheduleActionNotificationService,
    private val urlResolver: PreviewImageUrlResolver,
    private val log: Logger,
) {
    suspend fun complete(completion: AiSummaryCompletion): AiSummaryCompletionResult {
        val applied =
            tx.required {
                val snapshot = completion.snapshot
                val observedLink = linkRepository.findById(snapshot.linkId) ?: return@required null
                val folders =
                    folderRepository.findAllByIdsForUpdate(
                        listOfNotNull(completion.candidateFolderId),
                    )
                val candidate = folders.find { it.id == completion.candidateFolderId }
                val member =
                    candidate?.let {
                        folderMemberRepository.findByFolderIdAndUserIdForUpdate(
                            folderId = it.id!!,
                            userId = observedLink.ownerId,
                        )
                    }
                val link = linkRepository.findByIdForUpdate(snapshot.linkId) ?: return@required null
                val job = aiJobRepository.findById(snapshot.jobId) ?: return@required null
                val folderId =
                    LinkAiFolderDomainService.resolve(
                        link = link,
                        startedFolderId = snapshot.folderId,
                        candidateFolderId = completion.candidateFolderId,
                        candidate = candidate,
                        member = member,
                    )
                val response = completion.response
                aiJobRepository.update(
                    job.complete(
                        responseModelId = completion.responseModelId,
                        response = response.rawResponse,
                        completedAt =
                            Clock.System
                                .now(),
                    ),
                )
                val usageDate = LocalDate.now(ZoneOffset.UTC)
                val usage =
                    dailyUsageRepository.findByUserIdAndProviderIdAndUsageDate(
                        userProviderId = job.userProviderId,
                        modelId = completion.responseModelId,
                        usageDate = usageDate,
                    )
                val updatedUsage =
                    usage?.addUsage(response.usedTokens)
                        ?: DailyUsage(
                            userProviderId = job.userProviderId,
                            modelId = completion.responseModelId,
                            usageDate = usageDate,
                            requests = 1,
                            tokens = response.usedTokens,
                        )
                if (usage == null) {
                    dailyUsageRepository.insert(updatedUsage)
                } else {
                    dailyUsageRepository.update(updatedUsage)
                }
                val summarizedLink =
                    link
                        .update(
                            folderId = folderId,
                            url = link.url,
                            title = response.title,
                            summary = response.summary,
                            memo = link.memo,
                            tags = response.tags,
                            thumbnailUrl = link.thumbnailUrl,
                            sourceType = link.sourceType,
                            previewPublicBaseUrl = urlResolver.publicBaseUrl,
                            previewEnvironment = urlResolver.environment,
                        ).copyAiStatus(status = LinkStatus.A, lastAiJobId = snapshot.jobId)
                linkRepository.updateAiResult(
                    linkId = link.id!!,
                    folderId = summarizedLink.folderId,
                    title = summarizedLink.title,
                    summary = summarizedLink.summary,
                    tags = summarizedLink.tags,
                    status = summarizedLink.status,
                    lastAiJobId = summarizedLink.lastAiJobId,
                    clearPublication =
                        link.hasFolderChangedSince(folderId) &&
                            (link.folderId == null || candidate?.isPublished != true),
                )
                val actions =
                    response.actions.map {
                        actionRepository.insert(
                            Action(
                                linkId = link.id!!,
                                ownerId = link.ownerId,
                                title = it.title,
                                reminderAt = it.reminderAt,
                            ),
                        )
                    }
                AppliedAiSummary(
                    createdActions = actions,
                    folderKeptAfterMove = link.hasFolderChangedSince(snapshot.folderId),
                )
            } ?: return AiSummaryCompletionResult()

        return try {
            applied.createdActions
                .forEach { scheduleActionNotificationService.createForAction(it) }
            rescheduleOtherActions(linkId = completion.snapshot.linkId, createdActions = applied.createdActions)
            AiSummaryCompletionResult(folderKeptAfterMove = applied.folderKeptAfterMove)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.warn(
                "[AI_SUMMARY] Action notification scheduling failed after completion. jobId=${completion.snapshot.jobId}",
                error,
            )
            AiSummaryCompletionResult(schedulingFailed = true, folderKeptAfterMove = applied.folderKeptAfterMove)
        }
    }

    private suspend fun rescheduleOtherActions(
        linkId: Long,
        createdActions: List<Action>,
    ) {
        val createdActionIds = createdActions.map { it.id }

        tx
            .readOnly { actionRepository.findAllByLinkId(linkId) }
            .filterNot { it.id in createdActionIds }
            .forEach { scheduleActionNotificationService.replaceForAction(it) }
    }

    private data class AppliedAiSummary(
        val createdActions: List<Action>,
        val folderKeptAfterMove: Boolean,
    )
}
