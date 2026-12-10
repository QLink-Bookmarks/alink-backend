package com.qlink.ai.domain

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireNotOver
import com.qlink.common.error.requireTrue

@ConsistentCopyVisibility
data class AiPromptVariable private constructor(
    val name: String,
    val value: String,
) {
    companion object {
        internal const val NAME_PATTERN = "[A-Za-z][A-Za-z0-9_]{0,49}"
        private const val MAX_VALUE_LENGTH = 2_000
        private const val MAX_COUNT = 20
        private val namePattern = Regex(NAME_PATTERN)

        fun create(
            name: String,
            value: String,
        ): AiPromptVariable {
            namePattern.matches(name).requireTrue(ErrorCode.AI_PROMPT_VARIABLE_NAME_INVALID)
            value.requireNotOver(MAX_VALUE_LENGTH, ErrorCode.AI_PROMPT_VARIABLE_VALUE_OVER_MAX)
            return AiPromptVariable(name = name, value = value)
        }

        internal fun createAll(inputs: List<AiPromptVariableInput>): List<AiPromptVariable> {
            (inputs.size <= MAX_COUNT).requireTrue(ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX)
            val variables = inputs.map { create(name = it.name, value = it.value) }
            val names = variables.map { it.name }.toSet()
            (names.size == variables.size).requireTrue(ErrorCode.AI_PROMPT_VARIABLE_NAME_DUPLICATE)
            return variables
        }
    }
}
