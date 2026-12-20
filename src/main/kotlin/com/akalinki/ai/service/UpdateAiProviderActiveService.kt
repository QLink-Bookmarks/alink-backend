package com.akalinki.ai.service

import com.akalinki.ai.client.AiClientRouter
import com.akalinki.ai.dto.UpdateAiActiveRequest
import com.akalinki.ai.dto.UpdateAiActiveResponse
import com.akalinki.ai.repository.AiProviderRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner
import kotlin.time.Clock

class UpdateAiProviderActiveService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val aiProviderRepository: AiProviderRepository,
    private val aiClientRouter: AiClientRouter,
) {
    suspend fun updateAiProviderActive(
        loginId: Long,
        id: Long,
        request: UpdateAiActiveRequest,
    ): UpdateAiActiveResponse =
        tx.required {
            adminValidator.validate(loginId)
            val provider =
                aiProviderRepository.findById(id) ?: throw BusinessException(ErrorCode.AI_ADMIN_PROVIDER_NOT_FOUND)
            val changed =
                provider.changeActive(
                    isActive = request.isActive,
                    isExecutable = aiClientRouter.isExecutable(provider.type),
                    now =
                        Clock.System
                            .now(),
                )
            val saved = if (changed === provider) provider else aiProviderRepository.update(changed)
            UpdateAiActiveResponse(id = saved.id!!, isActive = saved.isActive, updatedAt = saved.updatedAt!!)
        }
}
