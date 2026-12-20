package com.akalinki.ai.service

import com.akalinki.ai.client.AiClientRouter
import com.akalinki.ai.dto.AdminAiModelResponse
import com.akalinki.ai.dto.AiProviderDetailResponse
import com.akalinki.ai.repository.AiProviderRepository
import com.akalinki.ai.repository.AvailableModelRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner

class GetAiProviderService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val aiProviderRepository: AiProviderRepository,
    private val availableModelRepository: AvailableModelRepository,
    private val aiClientRouter: AiClientRouter,
) {
    suspend fun getAiProvider(
        loginId: Long,
        id: Long,
    ): AiProviderDetailResponse =
        tx.readOnly {
            adminValidator.validate(loginId)
            val row =
                aiProviderRepository.findQuery(id) ?: throw BusinessException(ErrorCode.AI_ADMIN_PROVIDER_NOT_FOUND)
            AiProviderDetailResponse(
                id = row.id,
                type = row.type,
                baseUrl = row.baseUrl,
                isActive = row.isActive,
                isExecutable = aiClientRouter.isExecutable(row.type),
                createdAt = row.createdAt,
                updatedAt = row.updatedAt,
                models =
                    availableModelRepository.findQueries(id).map {
                        AdminAiModelResponse(
                            id = it.id,
                            model = it.model,
                            priority = it.priority,
                            rpdLimit = it.rpdLimit,
                            tpdLimit = it.tpdLimit,
                            isActive = it.isActive,
                            updatedAt = it.updatedAt,
                        )
                    },
            )
        }
}
