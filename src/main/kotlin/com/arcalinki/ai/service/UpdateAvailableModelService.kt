package com.arcalinki.ai.service

import com.arcalinki.ai.dto.UpdateAvailableModelRequest
import com.arcalinki.ai.dto.UpdateAvailableModelResponse
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import kotlin.time.Clock

class UpdateAvailableModelService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val availableModelRepository: AvailableModelRepository,
) {
    suspend fun updateAvailableModel(
        loginId: Long,
        id: Long,
        request: UpdateAvailableModelRequest,
    ): UpdateAvailableModelResponse =
        tx.required {
            adminValidator.validate(loginId)
            val model =
                availableModelRepository.findById(id) ?: throw BusinessException(ErrorCode.AI_ADMIN_MODEL_NOT_FOUND)
            val saved =
                availableModelRepository.update(
                    model.change(
                        priority = request.priority,
                        rpdLimit = request.rpdLimit,
                        tpdLimit = request.tpdLimit,
                        now =
                            Clock.System
                                .now(),
                    ),
                )
            UpdateAvailableModelResponse(id = saved.id!!, updatedAt = saved.updatedAt!!)
        }
}
