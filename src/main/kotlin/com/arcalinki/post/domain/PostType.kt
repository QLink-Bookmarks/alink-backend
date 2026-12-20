package com.arcalinki.post.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode

enum class PostType {
    ANNOUNCEMENT,
    FEEDBACK,
    ;

    fun validateManageable(isAdmin: Boolean) {
        if (this == ANNOUNCEMENT && !isAdmin) {
            throw BusinessException(ErrorCode.POST_ANNOUNCEMENT_FORBIDDEN)
        }
    }

    fun validateReadable(isAdmin: Boolean) {
        if (this == FEEDBACK && !isAdmin) {
            throw BusinessException(ErrorCode.POST_FEEDBACK_FORBIDDEN)
        }
    }

    fun validateEditable() {
        if (this != ANNOUNCEMENT) throw BusinessException(ErrorCode.POST_FEEDBACK_NOT_EDITABLE)
    }

    val hasImage: Boolean
        get() = this == FEEDBACK

    companion object {
        fun from(value: String): PostType =
            entries.firstOrNull {
                it.name
                    .equals(value, ignoreCase = true)
            }
                ?: throw BusinessException(ErrorCode.POST_TYPE_NOT_SUPPORTED)
    }
}
