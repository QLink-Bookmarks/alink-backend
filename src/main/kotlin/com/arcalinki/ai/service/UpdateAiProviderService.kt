package com.arcalinki.ai.service

import com.arcalinki.ai.dto.UpdateAiProviderRequest
import com.arcalinki.ai.dto.UpdateAiProviderResponse
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class UpdateAiProviderService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val aiProviderRepository: AiProviderRepository,
) {
    suspend fun updateAiProvider(
        loginId: Long,
        id: Long,
        request: UpdateAiProviderRequest,
    ): UpdateAiProviderResponse =
        tx.required {
            val user = userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            user.validateAdmin()
            val provider =
                aiProviderRepository.findById(id) ?: throw BusinessException(ErrorCode.AI_ADMIN_PROVIDER_NOT_FOUND)
            val saved =
                aiProviderRepository.update(
                    provider.changeBaseUrl(
                        baseUrl = request.baseUrl,
                        now =
                            Clock.System
                                .now(),
                    ),
                )
            UpdateAiProviderResponse(id = saved.id!!, baseUrl = saved.baseUrl, updatedAt = saved.updatedAt!!)
        }
}
