package com.arcalinki.auth.repository

import com.arcalinki.auth.domain.AuthProvider
import com.arcalinki.auth.domain.AuthProviderType

interface AuthProviderRepository {
    suspend fun findByProvider(
        providerType: AuthProviderType,
        providerId: String,
    ): AuthProvider?

    suspend fun findAllByUserId(userId: Long): List<AuthProvider>

    suspend fun insert(authProvider: AuthProvider): AuthProvider
}
