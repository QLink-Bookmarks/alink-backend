package com.arcalinki.ai.service

import com.arcalinki.ai.client.AiClientRouter
import com.arcalinki.ai.dto.AdminAiModelResponse
import com.arcalinki.ai.dto.AiProviderDetailResponse
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository

class GetAiProviderService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val availableModelRepository: AvailableModelRepository,
    private val aiClientRouter: AiClientRouter,
) {
    suspend fun getAiProvider(
        loginId: Long,
        id: Long,
    ): AiProviderDetailResponse =
        tx.readOnly {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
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
