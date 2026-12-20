package com.akalinki.ai.service

import com.akalinki.ai.dto.UpdateAiActiveRequest
import com.akalinki.ai.dto.UpdateAiActiveResponse
import com.akalinki.ai.repository.AvailableModelRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner
import kotlin.time.Clock

class UpdateAvailableModelActiveService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val availableModelRepository: AvailableModelRepository,
) {
    suspend fun updateAvailableModelActive(
        loginId: Long,
        id: Long,
        request: UpdateAiActiveRequest,
    ): UpdateAiActiveResponse =
        tx.required {
            adminValidator.validate(loginId)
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
