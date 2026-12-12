package com.qlink.ai.domain

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireNotOver
import com.qlink.common.error.requireTrue
import kotlin.time.Instant

class PromptVariable(
    val id: Long? = null,
    val providerId: Long?,
    val name: String,
    val value: String,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
) {
    companion object {
        internal const val NAME_PATTERN = "[A-Za-z][A-Za-z0-9_]{0,49}"
        private const val MAX_VALUE_LENGTH = 2_000
        private val namePattern = Regex(NAME_PATTERN)

        fun create(
            providerId: Long?,
            name: String,
            value: String,
            now: Instant,
        ): PromptVariable {
            namePattern.matches(name).requireTrue(ErrorCode.AI_PROMPT_VARIABLE_NAME_INVALID)
            value.requireNotOver(MAX_VALUE_LENGTH, ErrorCode.AI_PROMPT_VARIABLE_VALUE_OVER_MAX)
            return PromptVariable(providerId = providerId, name = name, value = value, updatedAt = now)
        }
    }
}
