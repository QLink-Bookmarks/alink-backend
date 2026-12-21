package com.arcalinki.auth.client

import com.arcalinki.auth.domain.AuthProviderType
import com.arcalinki.auth.dto.AuthPlatform
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode

class AuthResourceClientRouter(
    clients: List<AuthResourceClient>,
) {
    private val clientsByProvider = clients.associateBy { it.providerType }

    suspend fun getResource(
        providerType: AuthProviderType,
        token: String,
        platform: AuthPlatform,
    ): AuthResource {
        val client = clientsByProvider[providerType] ?: throw BusinessException(ErrorCode.AUTH_PROVIDER_NOT_SUPPORTED)

        return client.getResource(token, platform)
    }
}
