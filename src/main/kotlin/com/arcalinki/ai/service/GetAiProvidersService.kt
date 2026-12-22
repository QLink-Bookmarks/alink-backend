package com.arcalinki.ai.service

import com.arcalinki.ai.client.AiClientRouter
import com.arcalinki.ai.dto.AiProviderResponse
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository

class GetAiProvidersService(
    private val tx: TransactionRunner,
    private val aiProviderRepository: AiProviderRepository,
    private val userRepository: UserRepository,
    private val aiClientRouter: AiClientRouter,
) {
    suspend fun getAiProviders(
        loginId: Long? = null,
        includesInactive: Boolean = false,
    ): List<AiProviderResponse> =
        tx.readOnly {
            if (includesInactive) {
                loginId
                    ?.let {
                        userRepository.findById(it)
                    }?.validateAdmin()
                    ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            }
            aiProviderRepository
                .findListQueries(includesInactive)
                .map {
                    AiProviderResponse(
                        id = it.id,
                        type = it.type,
                        isActive = it.isActive,
                        isExecutable = aiClientRouter.isExecutable(it.type),
                        modelCount = it.modelCount,
                        activeModelCount = it.activeModelCount,
                        updatedAt = it.updatedAt,
                    )
                }
        }
}
