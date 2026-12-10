package com.qlink.ai.domain

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireFalse
import kotlin.time.Instant

class AiCommonPromptVariables(
    val variables: List<AiPromptVariable>,
    val updatedAt: Instant,
) {
    fun variableNames(): Set<String> = variables.map { it.name }.toSet()

    fun update(
        variables: List<AiPromptVariableInput>,
        namesInUse: Set<String>,
        now: Instant,
    ): AiCommonPromptVariables {
        val updated = AiCommonPromptVariables(variables = AiPromptVariable.createAll(variables), updatedAt = now)
        val removedNames = variableNames() - updated.variableNames()
        removedNames.any { it in namesInUse }.requireFalse(ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE)
        return updated
    }
}
