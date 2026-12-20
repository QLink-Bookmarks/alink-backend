package com.arcalinki.device.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode

enum class DevicePlatform {
    WEB,
    NATIVE,
    ;

    companion object {
        fun fromName(name: String): DevicePlatform =
            entries.firstOrNull {
                it.name
                    .equals(name, ignoreCase = true)
            }
                ?: throw BusinessException(ErrorCode.DEVICE_PLATFORM_NOT_SUPPORTED)
    }
}
