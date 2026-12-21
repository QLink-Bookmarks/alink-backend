package com.arcalinki.ai.service

import com.arcalinki.ai.client.AiClientRouter
import com.arcalinki.ai.domain.UserProvider
import com.arcalinki.ai.dto.AiApiKeyClientRequest
import com.arcalinki.ai.dto.AiApiKeyClientResponse
import com.arcalinki.ai.dto.PutAiUserProviderRequest
import com.arcalinki.ai.dto.PutAiUserProviderResponse
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.common.crypto.ApiKeyCipher
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository

class PutAiUserProviderService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val userProviderRepository: UserProviderRepository,
    private val aiClientRouter: AiClientRouter,
    private val apiKeyCipher: ApiKeyCipher,
) {
    suspend fun putAiUserProvider(
        loginId: Long,
        request: PutAiUserProviderRequest,
    ): PutAiUserProviderResponse =
        tx.required {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.USER_NOT_FOUND)
            val provider =
                aiProviderRepository.findById(request.providerId)
                    ?: throw BusinessException(ErrorCode.AI_PROVIDER_NOT_FOUND)

            provider.validateActive()
            val keyCheck =
                aiClientRouter.checkApiKey(
                    AiApiKeyClientRequest(
                        providerType = provider.type,
                        baseUrl = provider.baseUrl,
                        apiKey = request.apiKey,
                    ),
                )
            if (keyCheck is AiApiKeyClientResponse.Failure) {
                throw BusinessException(keyCheck.kind.errorCode)
            }

            val userProvider =
                UserProvider(
                    userId = loginId,
                    providerId = provider.id!!,
                    apiKey = apiKeyCipher.encrypt(request.apiKey),
                )

            val saved = userProviderRepository.save(userProvider)
            PutAiUserProviderResponse(id = saved.id!!)
        }
}
