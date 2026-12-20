package com.akalinki.auth.domain

import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireTrue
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
