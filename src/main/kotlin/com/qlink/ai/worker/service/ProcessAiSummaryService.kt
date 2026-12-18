package com.qlink.ai.worker.service

import com.qlink.ai.client.AiClientRouter
import com.qlink.ai.domain.AiFailureDetail
import com.qlink.ai.domain.AiJob
import com.qlink.ai.domain.AiJobFailure
import com.qlink.ai.domain.AiProvider
import com.qlink.ai.domain.AvailableModel
import com.qlink.ai.domain.PromptSpecType
import com.qlink.ai.domain.UserProvider
import com.qlink.ai.domain.service.AiModelAvailabilityDomainService
import com.qlink.ai.dto.AiSummaryClientFailureKind
import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.ai.dto.AiSummaryCompletion
import com.qlink.ai.dto.AiSummaryExecutionResult
import com.qlink.ai.dto.AiSummarySnapshot
import com.qlink.ai.repository.AiJobFailureRepository
import com.qlink.ai.repository.AiJobRepository
import com.qlink.ai.repository.AiProviderRepository
import com.qlink.ai.repository.AvailableModelRepository
import com.qlink.ai.repository.DailyUsageRepository
import com.qlink.ai.repository.PromptSpecOutputFieldRepository
import com.qlink.ai.repository.PromptSpecRepository
import com.qlink.ai.repository.PromptVariableRepository
import com.qlink.ai.repository.UserProviderRepository
import com.qlink.auth.domain.Role
import com.qlink.common.crypto.ApiKeyCipher
import com.qlink.common.transaction.TransactionRunner
import com.qlink.folder.repository.FolderRepository
import com.qlink.link.repository.LinkRepository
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
                            log.warn("[WORKER] User provider load failed. jobId=$jobId, userProviderId=${job.userProviderId}")
                            return@readOnly null
                        }
                val providerModels =
                    if (userProvider.userRole == Role.SUPER_ADMIN) {
                        availableModelRepository.findAllByProviderId(userProvider.providerId)
                    } else {
                        emptyList()
                    }
                val requestModel =
                    (providerModels.find { it.id == job.requestModelId } ?: availableModelRepository.findById(job.requestModelId))
                        ?.also {
                            log.info(
                                "[WORKER] Request model has been loaded. jobId=$jobId, requestModelId=${job.requestModelId}",
                            )
                        }
                        ?: run {
                            log.warn("[WORKER] Request model load failed. jobId=$jobId, requestModelId=${job.requestModelId}")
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
                            log.warn("[WORKER] AI provider load failed. jobId=$jobId, providerId=${userProvider.providerId}")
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
                            log.warn("[WORKER] User provider API key decrypt failed. jobId=$jobId, userProviderId=${userProvider.id}")
                            return@readOnly null
                        }

                val selectableFolderIds = folderRepository.findAllByOwnerId(link.ownerId).mapNotNull { it.id }.toSet()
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
            is ModelSelection.Rejected -> failed(jobId = jobId, detail = selection.detail)
            is ModelSelection.Available -> summarize(context = context, availableModels = selection.models)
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
        var lastFailure = AiJobFailure.cause(AiFailureDetail.UNCLASSIFIED)

        for (round in 1..cycles) {
            for (model in availableModels) {
                log.info("[WORKER] Trial model=${model.model}")

                val detail =
                    when (val attempt = createAttemptRequest(context = context, model = model)) {
                        is AttemptRequest.Rejected -> {
                            attempt.detail
                        }

                        is AttemptRequest.Ready -> {
                            when (val response = aiClientRouter.summarizeJob(attempt.request)) {
                                is AiSummaryClientResponse.Failure -> {
                                    failureDetail(response.kind)
                                }

                                is AiSummaryClientResponse.Success -> {
                                    if (response.linkId == null || response.linkId == context.snapshot.linkId) {
                                        return summarized(context = context, modelId = model.id!!, response = response)
                                    }
                                    AiFailureDetail.RESPONSE_LINK_MISMATCH
                                }
                            }
                        }
                    }

                lastFailure = AiJobFailure.cause(detail)
                val failure = lastFailure.forAttempt(aiJobId = jobId, modelId = model.id!!, round = round)
                tx.required { aiJobFailureRepository.insert(failure) }
                if (failure.stopsRetry()) return AiSummaryExecutionResult.Failed(jobId = jobId, cause = lastFailure)
            }
        }

        return AiSummaryExecutionResult.Failed(jobId = jobId, cause = lastFailure)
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
                    candidateFolderId = context.job.fixedFolderId ?: response.folderId?.takeIf { it in context.selectableFolderIds },
                    response = response,
                ),
        )

    private fun failed(
        jobId: Long,
        detail: AiFailureDetail,
    ): AiSummaryExecutionResult.Failed = AiSummaryExecutionResult.Failed(jobId = jobId, cause = AiJobFailure.cause(detail))

    private fun failureDetail(kind: AiSummaryClientFailureKind): AiFailureDetail =
        when (kind) {
            AiSummaryClientFailureKind.SOURCE_URL_INVALID -> AiFailureDetail.SOURCE_URL_INVALID
            AiSummaryClientFailureKind.SOURCE_FETCH_FAILED -> AiFailureDetail.SOURCE_FETCH_FAILED
            AiSummaryClientFailureKind.SOURCE_UNSUPPORTED_TYPE -> AiFailureDetail.SOURCE_UNSUPPORTED_TYPE
            AiSummaryClientFailureKind.SOURCE_TOO_LARGE -> AiFailureDetail.SOURCE_TOO_LARGE
            AiSummaryClientFailureKind.SOURCE_NOT_FOUND -> AiFailureDetail.SOURCE_NOT_FOUND
            AiSummaryClientFailureKind.SOURCE_LOGIN_REQUIRED -> AiFailureDetail.SOURCE_LOGIN_REQUIRED
            AiSummaryClientFailureKind.SOURCE_BOT_BLOCKED -> AiFailureDetail.SOURCE_BOT_BLOCKED
            AiSummaryClientFailureKind.SOURCE_PAYWALL -> AiFailureDetail.SOURCE_PAYWALL
            AiSummaryClientFailureKind.SOURCE_RESTRICTED_OTHER -> AiFailureDetail.SOURCE_RESTRICTED_OTHER
            AiSummaryClientFailureKind.PROMPT_BLOCKED -> AiFailureDetail.PROMPT_BLOCKED
            AiSummaryClientFailureKind.OUTPUT_BLOCKED -> AiFailureDetail.OUTPUT_BLOCKED
            AiSummaryClientFailureKind.REFUSED -> AiFailureDetail.REFUSED
            AiSummaryClientFailureKind.PROVIDER_AUTH_FAILED -> AiFailureDetail.PROVIDER_AUTH_FAILED
            AiSummaryClientFailureKind.PROVIDER_PERMISSION_DENIED -> AiFailureDetail.PROVIDER_PERMISSION_DENIED
            AiSummaryClientFailureKind.PROVIDER_QUOTA_EXHAUSTED -> AiFailureDetail.PROVIDER_QUOTA_EXHAUSTED
            AiSummaryClientFailureKind.PROVIDER_RATE_LIMITED -> AiFailureDetail.PROVIDER_RATE_LIMITED
            AiSummaryClientFailureKind.PROVIDER_MODEL_NOT_FOUND -> AiFailureDetail.PROVIDER_MODEL_NOT_FOUND
            AiSummaryClientFailureKind.PROVIDER_REQUEST_REJECTED -> AiFailureDetail.PROVIDER_REQUEST_REJECTED
            AiSummaryClientFailureKind.PROVIDER_SERVER_ERROR -> AiFailureDetail.PROVIDER_SERVER_ERROR
            AiSummaryClientFailureKind.PROVIDER_TIMEOUT -> AiFailureDetail.PROVIDER_TIMEOUT
            AiSummaryClientFailureKind.PROVIDER_CONNECTION_FAILED -> AiFailureDetail.PROVIDER_CONNECTION_FAILED
            AiSummaryClientFailureKind.RESPONSE_INCOMPLETE -> AiFailureDetail.RESPONSE_INCOMPLETE
            AiSummaryClientFailureKind.RESPONSE_OUTPUT_LIMIT -> AiFailureDetail.RESPONSE_OUTPUT_LIMIT
            AiSummaryClientFailureKind.RESPONSE_EMPTY -> AiFailureDetail.RESPONSE_EMPTY
            AiSummaryClientFailureKind.RESPONSE_MALFORMED -> AiFailureDetail.RESPONSE_MALFORMED
            AiSummaryClientFailureKind.RESPONSE_USAGE_INVALID -> AiFailureDetail.RESPONSE_USAGE_INVALID
            AiSummaryClientFailureKind.RESPONSE_LINK_MISMATCH -> AiFailureDetail.RESPONSE_LINK_MISMATCH
            AiSummaryClientFailureKind.APP_CONFIG_MISSING -> AiFailureDetail.APP_CONFIG_MISSING
        }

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
            val activeModels = AiModelAvailabilityDomainService.selectableModels(provider = provider, models = listOf(currentModel))
            if (activeModels.isEmpty()) return@readOnly AttemptRequest.Rejected(AiFailureDetail.MODEL_INACTIVE)

            val job = context.job
            val (systemPrompt, outputSchema) =
                when {
                    job.systemPrompt != null && job.outputSchema != null -> {
                        job.systemPrompt to job.outputSchema
                    }

                    job.systemPrompt == null && job.outputSchema == null -> {
                        val providerId = currentModel.providerId
                        val systemSpec = promptSpecRepository.findByProviderIdAndType(providerId = providerId, type = PromptSpecType.SYSTEM)
                        val userSpec = promptSpecRepository.findByProviderIdAndType(providerId = providerId, type = PromptSpecType.USER)
                        if (systemSpec == null || userSpec == null) {
                            return@readOnly AttemptRequest.Rejected(AiFailureDetail.APP_CONFIG_MISSING)
                        }
                        val variables = promptVariableRepository.findByProviderId(providerId)
                        val commonVariables = promptVariableRepository.findCommonVariables()
                        val outputFields = promptSpecOutputFieldRepository.findByProviderId(providerId)
                        systemSpec.render(variables = variables, commonVariables = commonVariables) to
                            provider.renderOutputSchema(outputFields)
                    }

                    else -> {
                        return@readOnly AttemptRequest.Rejected(AiFailureDetail.APP_CONFIG_MISSING)
                    }
                }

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
