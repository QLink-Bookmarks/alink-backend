package com.arcalinki.folder.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode

enum class FolderDeleteOption {
    MOVE,
    CASCADE,
    NULL,
    ;

    companion object {
        fun from(value: String?): FolderDeleteOption =
            when (value?.lowercase() ?: "null") {
                "move" -> MOVE
                "cascade" -> CASCADE
                "null" -> NULL
                else -> throw BusinessException(ErrorCode.COMMON_BAD_REQUEST)
            }
    }
}
