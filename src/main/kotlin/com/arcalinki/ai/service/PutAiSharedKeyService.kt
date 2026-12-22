package com.arcalinki.ai.service

import com.arcalinki.ai.client.AiClientRouter
import com.arcalinki.ai.domain.UserProvider
import com.arcalinki.ai.dto.AiApiKeyClientRequest
import com.arcalinki.ai.dto.AiApiKeyClientResponse
import com.arcalinki.ai.dto.PutAiSharedKeyRequest
import com.arcalinki.ai.dto.PutAiSharedKeyResponse
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.auth.domain.Role
import com.arcalinki.common.crypto.ApiKeyCipher
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireTrue
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository

class PutAiSharedKeyService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val userProviderRepository: UserProviderRepository,
    private val aiClientRouter: AiClientRouter,
    private val apiKeyCipher: ApiKeyCipher,
) {
    suspend fun putAiSharedKey(
        loginId: Long,
        providerId: Long,
        request: PutAiSharedKeyRequest,
    ): PutAiSharedKeyResponse =
        tx.required {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            (
                request.apiKey.length > 4 &&
                    request.apiKey
                        .isNotBlank()
            ).requireTrue(ErrorCode.AI_API_KEY_INVALID)
            val provider =
                aiProviderRepository.findById(providerId = providerId, forUpdate = true)
                    ?: throw BusinessException(ErrorCode.AI_ADMIN_PROVIDER_NOT_FOUND)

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
            val encryptedKey = apiKeyCipher.encrypt(request.apiKey)
            val existing = userProviderRepository.findFirstSharedByProviderId(providerId)
            if (existing != null) {
                userProviderRepository.update(existing.replaceApiKey(encryptedKey))
            } else {
                userProviderRepository
                    .insertIfAbsent(
                        UserProvider(
                            userId = loginId,
                            providerId = providerId,
                            userRole = Role.SUPER_ADMIN,
                            apiKey = encryptedKey,
                        ),
                    ).requireTrue(ErrorCode.AI_SHARED_KEY_PERSONAL_CONFLICT)
            }
            PutAiSharedKeyResponse(
                request.apiKey
                    .takeLast(4),
            )
        }
}
