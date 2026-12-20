package com.akalinki.auth.repository

import com.akalinki.auth.domain.AuthProvider
import com.akalinki.auth.domain.AuthProviderType

interface AuthProviderRepository {
    suspend fun findByProvider(
        providerType: AuthProviderType,
        providerId: String,
    ): AuthProvider?

    suspend fun findAllByUserId(userId: Long): List<AuthProvider>

    suspend fun insert(authProvider: AuthProvider): AuthProvider
}
