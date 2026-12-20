package com.arcalinki.user.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode

enum class UserEntryScreen(
    val code: String,
) {
    HOME("H"),
    LINKS("L"),
    ;

    companion object {
        fun fromCode(code: String): UserEntryScreen = entries.first { it.code == code }

        fun fromRequestName(requestName: String): UserEntryScreen =
            entries.firstOrNull { it.name == requestName }
                ?: throw BusinessException(ErrorCode.USER_ENTRY_SCREEN_NOT_SUPPORTED)
    }
}
