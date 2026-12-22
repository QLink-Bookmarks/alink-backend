package com.arcalinki.ai.service

import com.arcalinki.ai.dto.UpdateAiActiveRequest
import com.arcalinki.ai.dto.UpdateAiActiveResponse
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class UpdateAvailableModelActiveService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val availableModelRepository: AvailableModelRepository,
) {
    suspend fun updateAvailableModelActive(
        loginId: Long,
        id: Long,
        request: UpdateAiActiveRequest,
    ): UpdateAiActiveResponse =
        tx.required {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            val model =
                availableModelRepository.findById(id) ?: throw BusinessException(ErrorCode.AI_ADMIN_MODEL_NOT_FOUND)
            val changed =
                model.changeActive(
                    isActive = request.isActive,
                    now =
                        Clock.System
                            .now(),
                )
            val saved = if (changed === model) model else availableModelRepository.update(changed)
            UpdateAiActiveResponse(id = saved.id!!, isActive = saved.isActive, updatedAt = saved.updatedAt!!)
        }
}
