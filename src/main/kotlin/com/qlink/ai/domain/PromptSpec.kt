package com.qlink.ai.domain

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireFalse
import com.qlink.common.error.requireNotBlank
import com.qlink.common.error.requireNotOver
import com.qlink.common.error.requireTrue
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.time.Instant

class PromptSpec(
    val providerId: Long,
    val type: AiProviderType,
    val systemPrompt: String,
    val userPromptTemplate: String,
    val variables: List<PromptVariable>,
    val outputFields: List<PromptSpecOutputField>,
    val updatedAt: Instant,
) {
    fun renderUserPrompt(
        serverVariables: Map<ServerPromptVariable, String>,
        commonVariables: List<PromptVariable>,
    ): String =
        renderPrompt(
            prompt = userPromptTemplate,
            values = variableValues(commonVariables) + serverVariables.mapKeys { it.key.placeholderName },
        )

    fun renderSystemPrompt(commonVariables: List<PromptVariable>): String =
        renderPrompt(prompt = systemPrompt, values = variableValues(commonVariables))

    fun renderOutputSchema(): String = buildJsonObject { putOutputObject(parent = null) }.toString()

    private fun JsonObjectBuilder.putOutputObject(parent: SummaryOutputField?) {
        val fields = outputFields.filter { it.field.parent == parent }.sortedBy { it.field }
        put("type", "object")
        if (type != AiProviderType.GEMINI) put("additionalProperties", false)
        putJsonObject("properties") {
            fields.forEach { outputField ->
                putJsonObject(outputField.field.propertyName) { putOutputField(outputField) }
            }
        }
        putJsonArray("required") { fields.forEach { add(it.field.propertyName) } }
    }

    private fun JsonObjectBuilder.putOutputField(outputField: PromptSpecOutputField) {
        val field = outputField.field
        val fieldType = field.type(type)
        if (field.isNullable(type)) {
            put(
                "type",
                buildJsonArray {
                    add(fieldType.jsonType)
                    add("null")
                },
            )
        } else {
            put("type", fieldType.jsonType)
        }
        field.format?.let { put("format", it) }
        if (outputField.description.isNotEmpty()) put("description", outputField.description)
        when (fieldType) {
            OutputFieldType.STRING_ARRAY -> putJsonObject("items") { put("type", "string") }
            OutputFieldType.OBJECT_ARRAY -> putJsonObject("items") { putOutputObject(parent = field) }
            else -> Unit
        }
    }

    private fun variableValues(commonVariables: List<PromptVariable>): Map<String, String> =
        variables.associate { it.name to it.value } + commonVariables.associate { COMMON_PREFIX + it.name to it.value }

    companion object {
        private const val MAX_PROMPT_LENGTH = 10_000
        private const val COMMON_PREFIX = "common."
        private val placeholderPattern = Regex("""\{\{((?:common\.)?${PromptVariable.NAME_PATTERN})\}\}""")
        private val serverVariableNames = ServerPromptVariable.entries.map { it.placeholderName }.toSet()

        fun create(
            providerId: Long,
            type: AiProviderType,
            systemPrompt: String,
            userPromptTemplate: String,
            variables: List<PromptVariableInput>,
            outputFields: List<PromptSpecOutputFieldInput>,
            commonVariableNames: Set<String>,
            now: Instant,
        ): PromptSpec {
            systemPrompt.requireNotBlank(ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK)
            systemPrompt.requireNotOver(MAX_PROMPT_LENGTH, ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_OVER_MAX)
            userPromptTemplate.requireNotOver(MAX_PROMPT_LENGTH, ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_OVER_MAX)

            val promptVariables = PromptVariable.createAll(variables)
            val variableNames = promptVariables.map { it.name }.toSet()
            serverVariableNames.any { it in variableNames }.requireFalse(ErrorCode.AI_PROMPT_VARIABLE_NAME_RESERVED)

            val allowedNames = variableNames + commonVariableNames.map { COMMON_PREFIX + it }
            validateSystemPrompt(systemPrompt = systemPrompt, allowedNames = allowedNames)
            validateUserPrompt(template = userPromptTemplate, allowedNames = allowedNames + serverVariableNames)
            val promptOutputFields = PromptSpecOutputField.createAll(outputFields)

            return PromptSpec(
                providerId = providerId,
                type = type,
                systemPrompt = systemPrompt,
                userPromptTemplate = userPromptTemplate,
                variables = promptVariables.sortedBy { it.name },
                outputFields = promptOutputFields,
                updatedAt = now,
            )
        }

        internal fun commonVariableNamesIn(prompts: List<String>): Set<String> =
            prompts
                .flatMap { placeholdersIn(it) }
                .filter { it.startsWith(COMMON_PREFIX) }
                .map { it.removePrefix(COMMON_PREFIX) }
                .toSet()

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

        private fun placeholdersIn(prompt: String): Set<String> = placeholderPattern.findAll(prompt).map { it.groupValues[1] }.toSet()

        private fun renderPrompt(
            prompt: String,
            values: Map<String, String>,
        ): String = placeholderPattern.replace(prompt) { values[it.groupValues[1]] ?: it.value }
    }
}
