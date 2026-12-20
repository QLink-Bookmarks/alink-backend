package com.akalinki.ai.service

import com.akalinki.ai.dto.AiSharedKeyResponse
import com.akalinki.ai.repository.AiProviderRepository
import com.akalinki.ai.repository.UserProviderRepository
import com.akalinki.common.crypto.ApiKeyCipher
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner

class GetAiSharedKeyService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val aiProviderRepository: AiProviderRepository,
    private val userProviderRepository: UserProviderRepository,
    private val apiKeyCipher: ApiKeyCipher,
) {
    suspend fun getAiSharedKey(
        loginId: Long,
        providerId: Long,
    ): AiSharedKeyResponse =
        tx.readOnly {
            adminValidator.validate(loginId)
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
