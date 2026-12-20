package com.akalinki.auth.client

import com.akalinki.auth.domain.AuthProviderType
import com.akalinki.auth.dto.AuthPlatform
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode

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
