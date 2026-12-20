package com.arcalinki.ai.worker.service

import com.arcalinki.ai.client.AiClientRouter
import com.arcalinki.ai.domain.AiFailureDetail
import com.arcalinki.ai.domain.AiJob
import com.arcalinki.ai.domain.AiJobFailure
import com.arcalinki.ai.domain.AiProvider
import com.arcalinki.ai.domain.AvailableModel
import com.arcalinki.ai.domain.PromptSpecType
import com.arcalinki.ai.domain.UserProvider
import com.arcalinki.ai.domain.service.AiModelAvailabilityDomainService
import com.arcalinki.ai.dto.AiSummaryClientRequest
import com.arcalinki.ai.dto.AiSummaryClientResponse
import com.arcalinki.ai.dto.AiSummaryCompletion
import com.arcalinki.ai.dto.AiSummaryExecutionResult
import com.arcalinki.ai.dto.AiSummarySnapshot
import com.arcalinki.ai.repository.AiJobFailureRepository
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.DailyUsageRepository
import com.arcalinki.ai.repository.PromptSpecOutputFieldRepository
import com.arcalinki.ai.repository.PromptSpecRepository
import com.arcalinki.ai.repository.PromptVariableRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.auth.domain.Role
import com.arcalinki.common.crypto.ApiKeyCipher
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.link.repository.LinkRepository
import org.slf4j.Logger
import java.time.LocalDate
import java.time.ZoneOffset

class ProcessAiSummaryService(
    private val tx: TransactionRunner,
    private val aiJobRepository: AiJobRepository,
    private val aiJobFailureRepository: AiJobFailureRepository,
    private val userProviderRepository: UserProviderRepository,
    private val availableModelRepository: AvailableModelRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val promptSpecRepository: PromptSpecRepository,
    private val promptVariableRepository: PromptVariableRepository,
    private val promptSpecOutputFieldRepository: PromptSpecOutputFieldRepository,
    private val dailyUsageRepository: DailyUsageRepository,
    private val folderRepository: FolderRepository,
    private val linkRepository: LinkRepository,
    private val aiClientRouter: AiClientRouter,
    private val apiKeyCipher: ApiKeyCipher,
    private val log: Logger,
) {
    suspend fun proceed(jobId: Long): AiSummaryExecutionResult {
        val isStarted = tx.required { aiJobRepository.markStarted(aiJobId = jobId, staleAfter = AiJob.STALE_AFTER) }
        if (!isStarted) {
            log.info("[WORKER] Job is not runnable. jobId=$jobId")
            return AiSummaryExecutionResult.Skipped
        }

        val context =
            tx.readOnly {
                val job =
                    aiJobRepository
                        .findById(jobId)
                        ?.also { log.info("[WORKER] Job has been loaded. jobId=$jobId") }
                        ?: run {
                            log.warn("[WORKER] Job load failed. jobId=$jobId")
                            return@readOnly null
                        }
                val userProvider =
                    userProviderRepository
                        .findById(job.userProviderId)
                        ?.also {
                            log.info(
                                "[WORKER] User provider has been loaded. jobId=$jobId, userProviderId=${job.userProviderId}",
                            )
                        }
                        ?: run {
                            log.warn(
                                "[WORKER] User provider load failed. jobId=$jobId, userProviderId=${job.userProviderId}",
                            )
                            return@readOnly null
                        }
                val providerModels =
                    if (userProvider.userRole == Role.SUPER_ADMIN) {
                        availableModelRepository.findAllByProviderId(userProvider.providerId)
                    } else {
                        emptyList()
                    }
                val requestModel =
                    (
                        providerModels.find { it.id == job.requestModelId }
                            ?: availableModelRepository.findById(job.requestModelId)
                    )?.also {
                        log.info(
                            "[WORKER] Request model has been loaded. jobId=$jobId, requestModelId=${job.requestModelId}",
                        )
                    }
                        ?: run {
                            log.warn(
                                "[WORKER] Request model load failed. jobId=$jobId, requestModelId=${job.requestModelId}",
                            )
                            return@readOnly null
                        }
                val provider =
                    aiProviderRepository
                        .findById(userProvider.providerId)
                        ?.also {
                            log.info(
                                "[WORKER] AI provider has been loaded. jobId=$jobId, providerId=${userProvider.providerId}",
                            )
                        }
                        ?: run {
                            log.warn(
                                "[WORKER] AI provider load failed. jobId=$jobId, providerId=${userProvider.providerId}",
                            )
                            return@readOnly null
                        }
                val link =
                    linkRepository
                        .findById(job.linkId)
                        ?.also { log.info("[WORKER] Link has been loaded. jobId=$jobId, linkId=${job.linkId}") }
                        ?: run {
                            log.warn("[WORKER] Link load failed. jobId=$jobId, linkId=${job.linkId}")
                            return@readOnly null
                        }
                val apiKey =
                    apiKeyCipher
                        .decrypt(userProvider.apiKey)
                        ?.also {
                            log.info(
                                "[WORKER] User provider API key has been decrypted. jobId=$jobId, userProviderId=${userProvider.id}",
                            )
                        }
                        ?: run {
                            log.warn(
                                "[WORKER] User provider API key decrypt failed. jobId=$jobId, userProviderId=${userProvider.id}",
                            )
                            return@readOnly null
                        }

                val selectableFolderIds =
                    folderRepository
                        .findAllByOwnerId(link.ownerId)
                        .mapNotNull { it.id }
                        .toSet()
                val modelSelection =
                    selectAvailableModels(
                        userProvider = userProvider,
                        provider = provider,
                        requestModel = requestModel,
                        providerModels = providerModels,
                    )
                AiSummaryContext(
                    job = job,
                    userProvider = userProvider,
                    provider = provider,
                    apiKey = apiKey,
                    modelSelection = modelSelection,
                    selectableFolderIds = selectableFolderIds,
                    snapshot =
                        AiSummarySnapshot(
                            jobId = job.id!!,
                            linkId = link.id!!,
                            folderId = link.folderId,
                        ),
                )
            } ?: return AiSummaryExecutionResult.Aborted

        log.info(
            "[WORKER] Job Context has been loaded as jobId=$jobId, userProvider=${context.userProvider.id}, provider=${context.provider.type}",
        )

        return when (val selection = context.modelSelection) {
            is ModelSelection.Rejected -> {
                AiSummaryExecutionResult.Failed(
                    jobId = jobId,
                    reasonDetail = selection.detail,
                )
            }

            is ModelSelection.Available -> {
                summarize(context = context, availableModels = selection.models)
            }
        }
    }

    private suspend fun selectAvailableModels(
        userProvider: UserProvider,
        provider: AiProvider,
        requestModel: AvailableModel,
        providerModels: List<AvailableModel>,
    ): ModelSelection {
        val candidates = if (userProvider.userRole == Role.SUPER_ADMIN) providerModels else listOf(requestModel)
        val models = AiModelAvailabilityDomainService.selectableModels(provider = provider, models = candidates)
        if (models.isEmpty()) return ModelSelection.Rejected(AiFailureDetail.MODEL_INACTIVE)

        val usages =
            dailyUsageRepository
                .findAllByUserProviderAndUsageDate(
                    userProviderId = userProvider.id!!,
                    modelIds = models.map { it.id!! },
                    usageDate = LocalDate.now(ZoneOffset.UTC),
                ).associateBy { it.modelId }
        val availableModels = models.filterNot { model -> usages[model.id]?.isOverLimit(model) == true }
        return if (availableModels.isEmpty()) {
            ModelSelection.Rejected(AiFailureDetail.APP_DAILY_LIMIT_REACHED)
        } else {
            ModelSelection.Available(availableModels)
        }
    }

    private suspend fun summarize(
        context: AiSummaryContext,
        availableModels: List<AvailableModel>,
    ): AiSummaryExecutionResult {
        val jobId = context.snapshot.jobId
        val cycles = if (context.userProvider.userRole == Role.SUPER_ADMIN) MAX_MODEL_CYCLES else 1
        var lastFailure = AiFailureDetail.UNCLASSIFIED

        for (round in 1..cycles) {
            for (model in availableModels) {
                val result = summarizeAttempt(context = context, model = model)
                if (result !is AiSummaryExecutionResult.Failed) return result

                lastFailure = result.reasonDetail
                val failure =
                    AiJobFailure.forAttempt(
                        aiJobId = jobId,
                        modelId = model.id!!,
                        round = round,
                        reasonDetail = lastFailure,
                    )
                tx.required { aiJobFailureRepository.insert(failure) }
                if (failure.stopsRetry()) return result
            }
        }

        return AiSummaryExecutionResult.Failed(jobId = jobId, reasonDetail = lastFailure)
    }

    private suspend fun summarizeAttempt(
        context: AiSummaryContext,
        model: AvailableModel,
    ): AiSummaryExecutionResult {
        val jobId = context.snapshot.jobId
        log.info("[WORKER] Trial model=${model.model}")

        val request =
            when (val attempt = createAttemptRequest(context = context, model = model)) {
                is AttemptRequest.Rejected -> {
                    return AiSummaryExecutionResult.Failed(
                        jobId = jobId,
                        reasonDetail = attempt.detail,
                    )
                }

                is AttemptRequest.Ready -> {
                    attempt.request
                }
            }
        val response =
            when (val summary = aiClientRouter.summarize(request)) {
                is AiSummaryClientResponse.Failure -> {
                    return AiSummaryExecutionResult.Failed(jobId = jobId, reasonDetail = summary.kind.reasonDetail)
                }

                is AiSummaryClientResponse.Success -> {
                    summary
                }
            }
        if (response.linkId != null && response.linkId != context.snapshot.linkId) {
            return AiSummaryExecutionResult.Failed(jobId = jobId, reasonDetail = AiFailureDetail.RESPONSE_LINK_MISMATCH)
        }
        return summarized(context = context, modelId = model.id!!, response = response)
    }

    private fun summarized(
        context: AiSummaryContext,
        modelId: Long,
        response: AiSummaryClientResponse.Success,
    ): AiSummaryExecutionResult.Summarized =
        AiSummaryExecutionResult.Summarized(
            linkId = context.snapshot.linkId,
            completion =
                AiSummaryCompletion(
                    snapshot = context.snapshot,
                    responseModelId = modelId,
                    candidateFolderId =
                        context.job.fixedFolderId
                            ?: response.folderId
                                ?.takeIf { it in context.selectableFolderIds },
                    response = response,
                ),
        )

    private suspend fun createAttemptRequest(
        context: AiSummaryContext,
        model: AvailableModel,
    ): AttemptRequest =
        tx.readOnly {
            val provider =
                aiProviderRepository.findById(context.provider.id!!)
                    ?: return@readOnly AttemptRequest.Rejected(AiFailureDetail.MODEL_INACTIVE)
            val currentModel =
                availableModelRepository.findById(model.id!!)
                    ?: return@readOnly AttemptRequest.Rejected(AiFailureDetail.MODEL_INACTIVE)
            val activeModels =
                AiModelAvailabilityDomainService.selectableModels(
                    provider = provider,
                    models = listOf(currentModel),
                )
            if (activeModels.isEmpty()) return@readOnly AttemptRequest.Rejected(AiFailureDetail.MODEL_INACTIVE)

            val job = context.job
            val resolvedPrompt = resolvePrompt(job = job, provider = provider, providerId = currentModel.providerId)
            val (systemPrompt, outputSchema) =
                resolvedPrompt
                    ?: return@readOnly AttemptRequest.Rejected(AiFailureDetail.APP_CONFIG_MISSING)

            val request =
                AiSummaryClientRequest(
                    providerType = context.provider.type,
                    baseUrl = context.provider.baseUrl,
                    apiKey = context.apiKey,
                    model = model.model,
                    prompt = job.prompt,
                    systemPrompt = systemPrompt,
                    outputSchema = outputSchema,
                    requestedUrl = job.requestedUrl,
                )
            AttemptRequest.Ready(request)
        }

    private suspend fun resolvePrompt(
        job: AiJob,
        provider: AiProvider,
        providerId: Long,
    ): Pair<String, String>? {
        val systemPrompt = job.systemPrompt
        val outputSchema = job.outputSchema
        if (systemPrompt != null && outputSchema != null) return systemPrompt to outputSchema
        if (systemPrompt != null || outputSchema != null) return null

        val systemSpec =
            promptSpecRepository.findByProviderIdAndType(
                providerId = providerId,
                type = PromptSpecType.SYSTEM,
            )
        val userSpec =
            promptSpecRepository.findByProviderIdAndType(
                providerId = providerId,
                type = PromptSpecType.USER,
            )
        if (systemSpec == null || userSpec == null) return null

        val variables = promptVariableRepository.findByProviderId(providerId)
        val commonVariables = promptVariableRepository.findCommonVariables()
        val outputFields = promptSpecOutputFieldRepository.findByProviderId(providerId)
        return systemSpec.render(variables = variables, commonVariables = commonVariables) to
            provider.renderOutputSchema(outputFields)
    }

    private data class AiSummaryContext(
        val job: AiJob,
        val userProvider: UserProvider,
        val provider: AiProvider,
        val apiKey: String,
        val modelSelection: ModelSelection,
        val selectableFolderIds: Set<Long>,
        val snapshot: AiSummarySnapshot,
    )

    private sealed interface ModelSelection {
        data class Available(
            val models: List<AvailableModel>,
        ) : ModelSelection

        data class Rejected(
            val detail: AiFailureDetail,
        ) : ModelSelection
    }

    private sealed interface AttemptRequest {
        data class Ready(
            val request: AiSummaryClientRequest,
        ) : AttemptRequest

        data class Rejected(
            val detail: AiFailureDetail,
        ) : AttemptRequest
    }

    private companion object {
        const val MAX_MODEL_CYCLES = 5
    }
}
