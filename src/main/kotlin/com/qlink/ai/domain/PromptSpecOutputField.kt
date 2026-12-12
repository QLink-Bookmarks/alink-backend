package com.qlink.ai.domain

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireNotOver
import com.qlink.common.error.requireTrue

@ConsistentCopyVisibility
data class PromptSpecOutputField private constructor(
    val field: SummaryOutputField,
    val description: String,
) {
    companion object {
        private const val MAX_DESCRIPTION_LENGTH = 2_000

        fun create(
            field: SummaryOutputField,
            description: String,
        ): PromptSpecOutputField {
            description.requireNotOver(MAX_DESCRIPTION_LENGTH, ErrorCode.AI_PROMPT_SPEC_OUTPUT_FIELD_DESCRIPTION_OVER_MAX)
            return PromptSpecOutputField(field = field, description = description)
        }

        internal fun createAll(inputs: List<PromptSpecOutputFieldInput>): List<PromptSpecOutputField> {
            val fields = SummaryOutputField.entries
            val inputsByField = inputs.associateBy { it.field }
            (inputs.size == fields.size && inputsByField.size == fields.size)
                .requireTrue(ErrorCode.AI_PROMPT_SPEC_OUTPUT_FIELDS_MISMATCH)
            return inputs
                .map { create(field = it.field, description = it.description) }
                .sortedBy { it.field }
        }
    }
}
