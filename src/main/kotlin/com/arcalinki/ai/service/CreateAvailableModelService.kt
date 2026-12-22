package com.arcalinki.ai.service

import com.arcalinki.ai.domain.AvailableModel
import com.arcalinki.ai.dto.CreateAiResourceResponse
import com.arcalinki.ai.dto.CreateAvailableModelRequest
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class CreateAvailableModelService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val availableModelRepository: AvailableModelRepository,
) {
    suspend fun createAvailableModel(
        loginId: Long,
        request: CreateAvailableModelRequest,
    ): CreateAiResourceResponse =
        tx.required {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            aiProviderRepository.findById(request.providerId)
                ?: throw BusinessException(ErrorCode.AI_ADMIN_MODEL_PROVIDER_NOT_FOUND)
            val model =
                AvailableModel.create(
                    providerId = request.providerId,
                    model = request.model,
                    priority = request.priority,
                    rpdLimit = request.rpdLimit,
                    tpdLimit = request.tpdLimit,
                    now =
                        Clock.System
                            .now(),
                )
            if (availableModelRepository.findAllByProviderId(request.providerId).any {
                    it.model == request.model
                }
            ) {
                throw BusinessException(ErrorCode.AI_MODEL_DUPLICATE)
            }
            val saved = availableModelRepository.insert(model)
            CreateAiResourceResponse(id = saved.id!!)
        }
}
