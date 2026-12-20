package com.arcalinki.auth.domain

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireTrue
import kotlinx.serialization.Serializable

@Serializable
enum class Role {
    SUPER_ADMIN,
    ADMIN,
    NORMAL,
    GUEST,
    ;

    val isAdmin: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN

    fun validateAdmin() {
        isAdmin.requireTrue(ErrorCode.AUTH_ADMIN_REQUIRED)
    }
}
