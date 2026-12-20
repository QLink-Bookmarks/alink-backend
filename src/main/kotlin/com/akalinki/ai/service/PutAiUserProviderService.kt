package com.akalinki.ai.service

import com.akalinki.ai.client.AiClientRouter
import com.akalinki.ai.domain.UserProvider
import com.akalinki.ai.dto.AiApiKeyClientRequest
import com.akalinki.ai.dto.AiApiKeyClientResponse
import com.akalinki.ai.dto.PutAiUserProviderRequest
import com.akalinki.ai.dto.PutAiUserProviderResponse
import com.akalinki.ai.repository.AiProviderRepository
import com.akalinki.ai.repository.UserProviderRepository
import com.akalinki.common.crypto.ApiKeyCipher
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.user.repository.UserRepository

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
