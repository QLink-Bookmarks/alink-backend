package com.akalinki.auth.repository

import com.akalinki.auth.domain.AuthProvider
import com.akalinki.auth.domain.AuthProviderType
import com.akalinki.auth.repository.table.AuthProviders
import com.akalinki.auth.repository.table.fromDomain
import com.akalinki.auth.repository.table.toAuthProviderDomain
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.selectAll

class DbAuthProviderRepository : AuthProviderRepository {
    override suspend fun findByProvider(
        providerType: AuthProviderType,
        providerId: String,
    ): AuthProvider? =
        AuthProviders
            .selectAll()
            .where {
                (AuthProviders.providerType eq providerType.name) and
                    (AuthProviders.providerId eq providerId)
            }.singleOrNull()
            ?.toAuthProviderDomain()

    override suspend fun findAllByUserId(userId: Long): List<AuthProvider> =
        AuthProviders
            .selectAll()
            .where { AuthProviders.userId eq userId }
            .map { it.toAuthProviderDomain() }

    override suspend fun insert(authProvider: AuthProvider): AuthProvider =
        AuthProviders
            .insertReturning {
                it.fromDomain(authProvider)
            }.single()
            .toAuthProviderDomain()
}
