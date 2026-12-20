package com.arcalinki.ai.domain

import com.arcalinki.auth.domain.Role
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import kotlin.time.Instant

class UserProvider(
    val id: Long? = null,
    val userId: Long,
    val providerId: Long,
    val userRole: Role = Role.NORMAL,
    val apiKey: String,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
) {
    val isDefault: Boolean
        get() = userRole == Role.SUPER_ADMIN

    fun replaceApiKey(apiKey: String): UserProvider =
        UserProvider(
            id = id,
            userId = userId,
            providerId = providerId,
            userRole = userRole,
            apiKey = apiKey,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )

    fun validateAccessibleBy(userId: Long) {
        if (this.userId != userId && !isDefault) {
            throw BusinessException(ErrorCode.AI_USER_PROVIDER_ACCESS_DENIED)
        }
    }
}
