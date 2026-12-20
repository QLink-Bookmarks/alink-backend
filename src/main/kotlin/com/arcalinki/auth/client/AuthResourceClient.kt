package com.arcalinki.auth.client

import com.arcalinki.auth.domain.AuthProviderType
import com.arcalinki.auth.dto.AuthPlatform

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
