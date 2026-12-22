package com.arcalinki.appversion.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode

enum class AppPlatform {
    IOS,
    ANDROID,
    EXTENSION,
    ;

    companion object {
        fun from(value: String): AppPlatform =
            entries.firstOrNull {
                it.name
                    .equals(value, ignoreCase = true)
            }
                ?: throw BusinessException(ErrorCode.APP_VERSION_INVALID_PLATFORM)
    }
}
