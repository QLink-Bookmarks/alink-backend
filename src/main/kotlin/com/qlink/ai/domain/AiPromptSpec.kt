package com.qlink.ai.domain

import com.fasterxml.jackson.core.JsonFactoryBuilder
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.core.StreamReadConstraints
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireFalse
import com.qlink.common.error.requireNotBlank
import com.qlink.common.error.requireNotOver
import com.qlink.common.error.requireTrue
import kotlin.time.Instant

class AiPromptSpec(
    val id: Long,
    val type: AiProviderType,
    val systemPrompt: String,
    val userPromptTemplate: String,
    val variables: List<AiPromptVariable>,
    val outputSchema: String,
    val updatedAt: Instant,
) {
    fun update(
        systemPrompt: String,
        userPromptTemplate: String,
        variables: List<AiPromptVariableInput>,
        outputSchema: String,
        commonVariableNames: Set<String>,
        now: Instant,
    ): AiPromptSpec {
        systemPrompt.requireNotBlank(ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK)
        systemPrompt.requireNotOver(MAX_PROMPT_LENGTH, ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_OVER_MAX)
        userPromptTemplate.requireNotOver(MAX_PROMPT_LENGTH, ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_OVER_MAX)

        val promptVariables = AiPromptVariable.createAll(variables)
        val variableNames = promptVariables.map { it.name }.toSet()
        serverVariableNames.any { it in variableNames }.requireFalse(ErrorCode.AI_PROMPT_VARIABLE_NAME_RESERVED)

        val allowedNames = variableNames + commonVariableNames.map { COMMON_PREFIX + it }
        validateSystemPrompt(systemPrompt = systemPrompt, allowedNames = allowedNames)
        validateUserPrompt(template = userPromptTemplate, allowedNames = allowedNames + serverVariableNames)
        validateOutputSchema(outputSchema)

        return AiPromptSpec(
            id = id,
            type = type,
            systemPrompt = systemPrompt,
            userPromptTemplate = userPromptTemplate,
            variables = promptVariables,
            outputSchema = outputSchema,
            updatedAt = now,
        )
    }

    fun commonVariableNames(): Set<String> =
        (placeholdersIn(systemPrompt) + placeholdersIn(userPromptTemplate))
            .filter { it.startsWith(COMMON_PREFIX) }
            .map { it.removePrefix(COMMON_PREFIX) }
            .toSet()

    fun renderUserPrompt(
        serverVariables: Map<AiServerPromptVariable, String>,
        commonVariables: List<AiPromptVariable>,
    ): String =
        renderPrompt(
            prompt = userPromptTemplate,
            values = variableValues(commonVariables) + serverVariables.mapKeys { it.key.placeholderName },
        )

    fun renderSystemPrompt(commonVariables: List<AiPromptVariable>): String =
        renderPrompt(prompt = systemPrompt, values = variableValues(commonVariables))

    private fun variableValues(commonVariables: List<AiPromptVariable>): Map<String, String> =
        variables.associate { it.name to it.value } + commonVariables.associate { COMMON_PREFIX + it.name to it.value }

    private fun validateSystemPrompt(
        systemPrompt: String,
        allowedNames: Set<String>,
    ) {
        val names = placeholdersIn(systemPrompt)
        names.any { it in serverVariableNames }.requireFalse(ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_SERVER_VARIABLE)
        allowedNames.containsAll(names).requireTrue(ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE)
    }

    private fun validateUserPrompt(
        template: String,
        allowedNames: Set<String>,
    ) {
        val names = placeholdersIn(template)
        allowedNames.containsAll(names).requireTrue(ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE)
        names.containsAll(serverVariableNames).requireTrue(ErrorCode.AI_PROMPT_SPEC_REQUIRED_VARIABLE_MISSING)
    }

    private fun validateOutputSchema(outputSchema: String) {
        outputSchema.requireNotOver(MAX_SCHEMA_LENGTH, ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_OVER_MAX)
        val schema =
            try {
                schemaReader.readTree(outputSchema)
            } catch (_: JsonProcessingException) {
                throw BusinessException(ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_INVALID_JSON)
            }
        schema.isObject.requireTrue(ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_INVALID_JSON)
        val properties = schema.path("properties")
        requiredSchemaFields
            .all { field -> hasSchemaField(properties = properties, field = field) }
            .requireTrue(ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_FIELD_MISSING)
    }

    private fun hasSchemaField(
        properties: JsonNode,
        field: String,
    ): Boolean {
        val path = field.split("[].", limit = 2)
        val rootField = path.first()
        return if (path.size == 1) {
            properties.has(rootField)
        } else {
            properties
                .path(rootField)
                .path("items")
                .path("properties")
                .has(path.last())
        }
    }

    companion object {
        private const val MAX_PROMPT_LENGTH = 10_000
        private const val MAX_SCHEMA_LENGTH = 20_000
        private const val COMMON_PREFIX = "common."
        private val placeholderPattern = Regex("""\{\{((?:common\.)?${AiPromptVariable.NAME_PATTERN})\}\}""")
        private val serverVariableNames = AiServerPromptVariable.entries.map { it.placeholderName }.toSet()
        private val schemaReader =
            ObjectMapper(
                JsonFactoryBuilder()
                    .streamReadConstraints(
                        StreamReadConstraints
                            .builder()
                            .maxNestingDepth(MAX_SCHEMA_LENGTH)
                            .maxNumberLength(MAX_SCHEMA_LENGTH)
                            .build(),
                    ).build(),
            ).reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)

        val requiredSchemaFields = listOf("id", "title", "summary", "folderId", "tags", "todos", "todos[].title", "todos[].reminderAt")

        private fun placeholdersIn(prompt: String): Set<String> = placeholderPattern.findAll(prompt).map { it.groupValues[1] }.toSet()

        private fun renderPrompt(
            prompt: String,
            values: Map<String, String>,
        ): String = placeholderPattern.replace(prompt) { values[it.groupValues[1]] ?: it.value }
    }
}
