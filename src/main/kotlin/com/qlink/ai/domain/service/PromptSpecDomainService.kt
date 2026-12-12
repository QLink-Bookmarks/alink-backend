package com.qlink.ai.domain.service

import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.PromptSpecOutputFieldInput
import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.domain.PromptVariableInput
import com.qlink.ai.domain.ServerPromptVariable
import com.qlink.ai.domain.SummaryOutputField
import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireFalse
import com.qlink.common.error.requireTrue
import kotlin.time.Instant

object PromptSpecDomainService {
    private const val MAX_VARIABLE_COUNT = 20
    private val serverVariableNames = ServerPromptVariable.entries.map { it.placeholderName }.toSet()

    fun createVariables(
        providerId: Long?,
        inputs: List<PromptVariableInput>,
        now: Instant,
    ): List<PromptVariable> {
        (inputs.size <= MAX_VARIABLE_COUNT).requireTrue(ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX)
        val variables = inputs.map { PromptVariable.create(providerId = providerId, name = it.name, value = it.value, now = now) }
        (variables.map { it.name }.toSet().size == variables.size).requireTrue(ErrorCode.AI_PROMPT_VARIABLE_NAME_DUPLICATE)
        return variables
    }

    fun validateProviderPrompts(
        systemPrompt: PromptSpec,
        userPrompt: PromptSpec,
        variables: List<PromptVariable>,
        commonVariables: List<PromptVariable>,
    ) {
        val variableNames = variables.map { it.name }.toSet()
        serverVariableNames.any { it in variableNames }.requireFalse(ErrorCode.AI_PROMPT_VARIABLE_NAME_RESERVED)

        val allowedNames = variableNames + commonVariables.map { PromptSpec.COMMON_PREFIX + it.name }
        val systemNames = systemPrompt.placeholderNames()
        systemNames.any { it in serverVariableNames }.requireFalse(ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_SERVER_VARIABLE)
        allowedNames.containsAll(systemNames).requireTrue(ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE)

        val userNames = userPrompt.placeholderNames()
        (allowedNames + serverVariableNames).containsAll(userNames).requireTrue(ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE)
        userNames.containsAll(serverVariableNames).requireTrue(ErrorCode.AI_PROMPT_SPEC_REQUIRED_VARIABLE_MISSING)
    }

    fun createOutputFields(
        providerId: Long,
        inputs: List<PromptSpecOutputFieldInput>,
        now: Instant,
    ): List<PromptSpecOutputField> {
        val fieldCount = SummaryOutputField.entries.size
        (inputs.size == fieldCount && inputs.map { it.field }.toSet().size == fieldCount)
            .requireTrue(ErrorCode.AI_PROMPT_SPEC_OUTPUT_FIELDS_MISMATCH)
        return inputs
            .map { PromptSpecOutputField.create(providerId = providerId, field = it.field, description = it.description, now = now) }
            .sortedBy { it.field }
    }

    fun validateCommonVariables(
        currentVariables: List<PromptVariable>,
        variables: List<PromptVariable>,
        prompts: List<PromptSpec>,
    ) {
        val removedNames = currentVariables.map { it.name }.toSet() - variables.map { it.name }.toSet()
        prompts
            .any { spec -> spec.commonVariableNames().any { it in removedNames } }
            .requireFalse(ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE)
    }
}
