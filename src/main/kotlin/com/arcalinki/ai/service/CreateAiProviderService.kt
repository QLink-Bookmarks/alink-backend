package com.arcalinki.ai.service

import com.arcalinki.ai.domain.AiProvider
import com.arcalinki.ai.dto.CreateAiProviderRequest
import com.arcalinki.ai.dto.CreateAiResourceResponse
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner

class CreateAiProviderService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val aiProviderRepository: AiProviderRepository,
) {
    suspend fun createAiProvider(
        loginId: Long,
        request: CreateAiProviderRequest,
    ): CreateAiResourceResponse =
        tx.required {
            adminValidator.validate(loginId)
            if (aiProviderRepository.findByType(request.type) !=
                null
            ) {
                throw BusinessException(ErrorCode.AI_PROVIDER_DUPLICATE_TYPE)
            }
            val saved = aiProviderRepository.insert(AiProvider.create(type = request.type, baseUrl = request.baseUrl))
            CreateAiResourceResponse(id = saved.id!!)
        }
}
