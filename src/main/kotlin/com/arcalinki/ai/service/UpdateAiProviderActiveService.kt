package com.arcalinki.ai.service

import com.arcalinki.ai.client.AiClientRouter
import com.arcalinki.ai.dto.UpdateAiActiveRequest
import com.arcalinki.ai.dto.UpdateAiActiveResponse
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class UpdateAiProviderActiveService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val aiClientRouter: AiClientRouter,
) {
    suspend fun updateAiProviderActive(
        loginId: Long,
        id: Long,
        request: UpdateAiActiveRequest,
    ): UpdateAiActiveResponse =
        tx.required {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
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
