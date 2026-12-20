package com.akalinki.ai.service

import com.akalinki.ai.domain.AiProvider
import com.akalinki.ai.dto.CreateAiProviderRequest
import com.akalinki.ai.dto.CreateAiResourceResponse
import com.akalinki.ai.repository.AiProviderRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner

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
