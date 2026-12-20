package com.arcalinki.ai.domain.service

import com.arcalinki.ai.domain.PromptSpec
import com.arcalinki.ai.domain.PromptSpecOutputField
import com.arcalinki.ai.domain.PromptVariable
import com.arcalinki.ai.domain.ServerPromptVariable
import com.arcalinki.ai.domain.SummaryOutputField
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.error.requireTrue

object PromptSpecDomainService {
    private const val MAX_VARIABLE_COUNT = 20
    private val serverVariableNames =
        ServerPromptVariable.entries
            .map { it.placeholderName }
            .toSet()

    fun validateVariables(variables: List<PromptVariable>) {
        (variables.size <= MAX_VARIABLE_COUNT).requireTrue(ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX)
        (
            variables
                .map { it.name }
                .toSet()
                .size == variables.size
        ).requireTrue(
            ErrorCode.AI_PROMPT_VARIABLE_NAME_DUPLICATE,
        )
    }

    fun validateProviderPrompts(
        systemPrompt: PromptSpec,
        userPrompt: PromptSpec,
        variables: List<PromptVariable>,
        commonVariables: List<PromptVariable>,
    ) {
        val variableNames =
            variables
                .map { it.name }
                .toSet()
        serverVariableNames
            .any { it in variableNames }
            .requireFalse(ErrorCode.AI_PROMPT_VARIABLE_NAME_RESERVED)

        val allowedNames = variableNames + commonVariables.map { PromptSpec.COMMON_PREFIX + it.name }
        val systemNames = systemPrompt.placeholderNames()
        systemNames.any { it in serverVariableNames }.requireFalse(
            ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_SERVER_VARIABLE,
        )
        allowedNames
            .containsAll(systemNames)
            .requireTrue(ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE)

        val userNames = userPrompt.placeholderNames()
        (allowedNames + serverVariableNames)
            .containsAll(
                userNames,
            ).requireTrue(ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE)
        userNames
            .containsAll(serverVariableNames)
            .requireTrue(ErrorCode.AI_PROMPT_SPEC_REQUIRED_VARIABLE_MISSING)
    }

    fun validateOutputFields(outputFields: List<PromptSpecOutputField>) {
        val fieldCount = SummaryOutputField.entries.size
        (
            outputFields.size == fieldCount && outputFields
                .map { it.field }
                .toSet()
                .size == fieldCount
        ).requireTrue(ErrorCode.AI_PROMPT_SPEC_OUTPUT_FIELDS_MISMATCH)
    }

    fun validateCommonVariableRemoval(
        removedNames: Set<String>,
        prompts: List<PromptSpec>,
    ) {
        prompts
            .any { spec ->
                spec
                    .commonVariableNames()
                    .any { it in removedNames }
            }.requireFalse(ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE)
    }
}
