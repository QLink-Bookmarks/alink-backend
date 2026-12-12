package com.qlink.ai.domain

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireNotOver
import kotlin.time.Instant

class PromptSpecOutputField(
    val id: Long? = null,
    val providerId: Long,
    val field: SummaryOutputField,
    val description: String,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
) {
    internal fun validateDescription() {
        description.requireNotOver(MAX_DESCRIPTION_LENGTH, ErrorCode.AI_PROMPT_SPEC_OUTPUT_FIELD_DESCRIPTION_OVER_MAX)
    }

    companion object {
        private const val MAX_DESCRIPTION_LENGTH = 2_000
    }
}
