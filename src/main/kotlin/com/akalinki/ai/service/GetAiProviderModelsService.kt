package com.akalinki.ai.service

import com.akalinki.ai.domain.UserProvider
import com.akalinki.ai.domain.service.AiModelAvailabilityDomainService
import com.akalinki.ai.dto.AiProviderModelResponse
import com.akalinki.ai.dto.AiProviderModelsResponse
import com.akalinki.ai.repository.AiProviderRepository
import com.akalinki.ai.repository.AvailableModelRepository
import com.akalinki.ai.repository.UserProviderRepository
import com.akalinki.auth.domain.Role
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.user.repository.UserRepository

private const val DEFAULT_MODEL_NAME = "DEFAULT"

class GetAiProviderModelsService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val userProviderRepository: UserProviderRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val availableModelRepository: AvailableModelRepository,
) {
    suspend fun getAiProviderModels(
        loginId: Long?,
        isMine: Boolean,
    ): List<AiProviderModelsResponse> =
        tx.readOnly {
            if (isMine) {
                getMyProviderModels(loginId ?: throw BusinessException(ErrorCode.AUTH_ACCESS_TOKEN_MISSING))
            } else {
                getAvailableProviderModels()
            }
        }

    private suspend fun getMyProviderModels(loginId: Long): List<AiProviderModelsResponse> {
        userRepository
            .emptyById(loginId)
            .requireFalse(ErrorCode.USER_NOT_FOUND)

        val userProviders = userProviderRepository.findAllByUserId(loginId)
        val superAdminProviders = userProviderRepository.findAllByRole(Role.SUPER_ADMIN)
        val userProvidersByProviderId = userProviders.associateBy { it.providerId }
        val defaultProvidersByProviderId =
            superAdminProviders
                .distinctBy { it.providerId }
                .associateBy { it.providerId }

        return (userProvidersByProviderId.keys + defaultProvidersByProviderId.keys)
            .map { providerId ->
                providerId.toResponse(
                    userProvider = userProvidersByProviderId[providerId],
                    defaultProvider = defaultProvidersByProviderId[providerId],
                )
            }.filter {
                it.models
                    .isNotEmpty()
            }.sortedWith(compareBy({ it.providerType.name }, { it.providerId }))
    }

    private suspend fun getAvailableProviderModels(): List<AiProviderModelsResponse> =
        aiProviderRepository
            .findAll()
            .map { provider ->
                val providerId = provider.id!!

                AiProviderModelsResponse(
                    providerId = providerId,
                    providerType = provider.type,
                    models =
                        AiModelAvailabilityDomainService
                            .selectableModels(
                                provider = provider,
                                models = availableModelRepository.findAllByProviderId(providerId),
                            ).map {
                                AiProviderModelResponse(
                                    id = it.id!!,
                                    model = it.model,
                                    priority = it.priority,
                                )
                            },
                )
            }.filter {
                it.models
                    .isNotEmpty()
            }.sortedWith(compareBy({ it.providerType.name }, { it.providerId }))

    private suspend fun Long.toResponse(
        userProvider: UserProvider?,
        defaultProvider: UserProvider?,
    ): AiProviderModelsResponse {
        val providerId = this
        val provider =
            aiProviderRepository.findById(providerId) ?: throw BusinessException(ErrorCode.AI_USER_PROVIDER_NOT_FOUND)
        val models =
            AiModelAvailabilityDomainService.selectableModels(
                provider = provider,
                models = availableModelRepository.findAllByProviderId(providerId),
            )

        return AiProviderModelsResponse(
            providerId = provider.id!!,
            providerType = provider.type,
            models =
                buildList {
                    defaultProvider?.let { provider ->
                        models
                            .take(1)
                            .map {
                                AiProviderModelResponse(
                                    id = it.id!!,
                                    model = DEFAULT_MODEL_NAME,
                                    priority = it.priority,
                                    userProviderId = provider.id!!,
                                )
                            }.let(::addAll)
                    }

                    userProvider
                        ?.takeUnless { it.userRole == Role.SUPER_ADMIN }
                        ?.let { provider ->
                            models
                                .map {
                                    AiProviderModelResponse(
                                        id = it.id!!,
                                        model = it.model,
                                        priority = it.priority,
                                        userProviderId = provider.id!!,
                                    )
                                }.let(::addAll)
                        }
                },
        )
    }
}
