package com.arcalinki.ai.domain

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireNotOver
import kotlin.time.Instant

class PromptSpecOutputField(
    val id: Long? = null,
    val providerId: Long,
    val field: SummaryOutputField,
    val description: String,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
) {
    fun changeDescription(
        description: String,
        now: Instant,
    ): PromptSpecOutputField {
        validateDescription(description)
        if (this.description == description) return this
        return PromptSpecOutputField(
            id = id,
            providerId = providerId,
            field = field,
            description = description,
            createdAt = createdAt,
            updatedAt = now,
        )
    }

    companion object {
        private const val MAX_DESCRIPTION_LENGTH = 2_000

        fun create(
            providerId: Long,
            field: SummaryOutputField,
            description: String,
            now: Instant,
        ): PromptSpecOutputField {
            validateDescription(description)
            return PromptSpecOutputField(
                providerId = providerId,
                field = field,
                description = description,
                updatedAt = now,
            )
        }

        private fun validateDescription(description: String) {
            description.requireNotOver(
                MAX_DESCRIPTION_LENGTH,
                ErrorCode.AI_PROMPT_SPEC_OUTPUT_FIELD_DESCRIPTION_OVER_MAX,
            )
        }
    }
}
