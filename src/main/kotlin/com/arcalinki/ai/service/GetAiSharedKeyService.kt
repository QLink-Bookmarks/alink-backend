package com.arcalinki.ai.service

import com.arcalinki.ai.dto.AiSharedKeyResponse
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.common.crypto.ApiKeyCipher
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository

class GetAiSharedKeyService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val userProviderRepository: UserProviderRepository,
    private val apiKeyCipher: ApiKeyCipher,
) {
    suspend fun getAiSharedKey(
        loginId: Long,
        providerId: Long,
    ): AiSharedKeyResponse =
        tx.readOnly {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            aiProviderRepository.findQuery(providerId) ?: throw BusinessException(ErrorCode.AI_ADMIN_PROVIDER_NOT_FOUND)

            val lastFour =
                userProviderRepository
                    .findFirstSharedByProviderId(providerId)
                    ?.let { credential ->
                        val key =
                            apiKeyCipher
                                .decrypt(credential.apiKey)
                                ?.takeIf { it.length > 4 }
                                ?: throw BusinessException(ErrorCode.AI_API_KEY_MISSING)
                        key.takeLast(4)
                    }
            AiSharedKeyResponse(lastFour)
        }
}
