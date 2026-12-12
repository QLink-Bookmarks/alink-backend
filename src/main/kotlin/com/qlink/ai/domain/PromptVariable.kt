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
    private fun update(requested: PromptVariable): PromptVariable? {
        if (value == requested.value) return null
        return PromptVariable(
            id = id,
            providerId = providerId,
            name = name,
            value = requested.value,
            createdAt = createdAt,
            updatedAt = requested.updatedAt,
        )
    }

    companion object {
        internal const val NAME_PATTERN = "[A-Za-z][A-Za-z0-9_]{0,49}"
        private const val MAX_VALUE_LENGTH = 2_000
        private val namePattern = Regex(NAME_PATTERN)

        fun rowsToSave(
            current: List<PromptVariable>,
            requested: List<PromptVariable>,
        ): List<PromptVariable> {
            val currentByName = current.associateBy { it.name }
            return requested.mapNotNull { variable ->
                val saved = currentByName[variable.name]
                if (saved == null) variable else saved.update(variable)
            }
        }

        fun removedNames(
            current: List<PromptVariable>,
            requested: List<PromptVariable>,
        ): Set<String> = current.map { it.name }.toSet() - requested.map { it.name }.toSet()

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
