package com.akalinki.ai.service

import com.akalinki.ai.client.AiClientRouter
import com.akalinki.ai.domain.UserProvider
import com.akalinki.ai.dto.AiApiKeyClientRequest
import com.akalinki.ai.dto.AiApiKeyClientResponse
import com.akalinki.ai.dto.PutAiSharedKeyRequest
import com.akalinki.ai.dto.PutAiSharedKeyResponse
import com.akalinki.ai.repository.AiProviderRepository
import com.akalinki.ai.repository.UserProviderRepository
import com.akalinki.auth.domain.Role
import com.akalinki.common.crypto.ApiKeyCipher
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireTrue
import com.akalinki.common.transaction.TransactionRunner

class PutAiSharedKeyService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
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
            adminValidator.validate(loginId)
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
