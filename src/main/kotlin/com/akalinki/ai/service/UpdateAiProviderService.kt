package com.akalinki.ai.service

import com.akalinki.ai.dto.UpdateAiProviderRequest
import com.akalinki.ai.dto.UpdateAiProviderResponse
import com.akalinki.ai.repository.AiProviderRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner
import kotlin.time.Clock

class UpdateAiProviderService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val aiProviderRepository: AiProviderRepository,
) {
    suspend fun updateAiProvider(
        loginId: Long,
        id: Long,
        request: UpdateAiProviderRequest,
    ): UpdateAiProviderResponse =
        tx.required {
            adminValidator.validate(loginId)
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
