package com.akalinki.auth.client

import com.akalinki.auth.domain.AuthProviderType
import com.akalinki.auth.dto.AuthPlatform

data class AuthResource(
    val providerType: AuthProviderType,
    val providerId: String,
)

interface AuthResourceClient {
    val providerType: AuthProviderType

    suspend fun getResource(
        token: String,
        platform: AuthPlatform,
    ): AuthResource
}
