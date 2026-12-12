package com.qlink.ai.domain

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireNotBlank
import com.qlink.common.error.requireNotOver
import kotlin.time.Instant

class PromptSpec(
    val id: Long? = null,
    val providerId: Long?,
    val type: PromptSpecType,
    val content: String,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
) {
    fun changeContent(
        content: String,
        now: Instant,
    ): PromptSpec {
        validateContent(type = type, content = content)
        if (this.content == content) return this
        return PromptSpec(
            id = id,
            providerId = providerId,
            type = type,
            content = content,
            createdAt = createdAt,
            updatedAt = now,
        )
    }

    fun render(
        variables: List<PromptVariable>,
        commonVariables: List<PromptVariable>,
        serverVariables: Map<ServerPromptVariable, String> = emptyMap(),
    ): String {
        val values =
            variables.associate { it.name to it.value } +
                commonVariables.associate { COMMON_PREFIX + it.name to it.value } +
                serverVariables.mapKeys { it.key.placeholderName }
        return placeholderPattern.replace(content) { values[it.groupValues[1]] ?: it.value }
    }

    internal fun placeholderNames(): Set<String> = placeholderPattern.findAll(content).map { it.groupValues[1] }.toSet()

    internal fun commonVariableNames(): Set<String> =
        placeholderNames().filter { it.startsWith(COMMON_PREFIX) }.map { it.removePrefix(COMMON_PREFIX) }.toSet()

    companion object {
        internal const val COMMON_PREFIX = "common."
        private const val MAX_PROMPT_LENGTH = 10_000
        private val placeholderPattern = Regex("""\{\{((?:common\.)?${PromptVariable.NAME_PATTERN})\}\}""")

        fun create(
            providerId: Long?,
            type: PromptSpecType,
            content: String,
            now: Instant,
        ): PromptSpec {
            validateContent(type = type, content = content)
            return PromptSpec(providerId = providerId, type = type, content = content, updatedAt = now)
        }

        private fun validateContent(
            type: PromptSpecType,
            content: String,
        ) {
            when (type) {
                PromptSpecType.SYSTEM -> {
                    content.requireNotBlank(ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK)
                    content.requireNotOver(MAX_PROMPT_LENGTH, ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_OVER_MAX)
                }

                PromptSpecType.USER -> {
                    content.requireNotOver(MAX_PROMPT_LENGTH, ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_OVER_MAX)
                }
            }
        }
    }
}
