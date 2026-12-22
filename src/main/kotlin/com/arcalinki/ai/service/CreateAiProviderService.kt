package com.arcalinki.ai.service

import com.arcalinki.ai.domain.AiProvider
import com.arcalinki.ai.dto.CreateAiProviderRequest
import com.arcalinki.ai.dto.CreateAiResourceResponse
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository

class CreateAiProviderService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val aiProviderRepository: AiProviderRepository,
) {
    suspend fun createAiProvider(
        loginId: Long,
        request: CreateAiProviderRequest,
    ): CreateAiResourceResponse =
        tx.required {
            val user = userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            user.validateAdmin()
            if (aiProviderRepository.findByType(request.type) !=
                null
            ) {
                throw BusinessException(ErrorCode.AI_PROVIDER_DUPLICATE_TYPE)
            }
            val saved = aiProviderRepository.insert(AiProvider.create(type = request.type, baseUrl = request.baseUrl))
            CreateAiResourceResponse(id = saved.id!!)
        }
}
