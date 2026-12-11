package com.qlink.support.fixture

import com.qlink.ai.client.AiSummarySpec
import com.qlink.ai.domain.AiCommonPromptVariables
import com.qlink.ai.domain.AiPromptOutputField
import com.qlink.ai.domain.AiPromptOutputFieldInput
import com.qlink.ai.domain.AiPromptSpec
import com.qlink.ai.domain.AiPromptVariable
import com.qlink.ai.domain.AiPromptVariableInput
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.AiServerPromptVariable
import com.qlink.ai.domain.AiSummaryOutputField
import com.qlink.ai.dto.AiPromptOutputFieldRequest
import com.qlink.ai.dto.AiPromptVariableRequest
import com.qlink.ai.dto.UpdateAiPromptSpecRequest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object AiPromptFixture {
    fun variableInput(
        name: String = "variable_${RandomFixture.randomId()}",
        value: String = RandomFixture.randomSentenceWithMax(100),
    ): AiPromptVariableInput = AiPromptVariableInput(name = name, value = value)

    fun variable(
        name: String = "variable_${RandomFixture.randomId()}",
        value: String = RandomFixture.randomSentenceWithMax(100),
    ): AiPromptVariable = AiPromptVariable.create(name = name, value = value)

    fun variableRequest(
        name: String = "variable_${RandomFixture.randomId()}",
        value: String = RandomFixture.randomSentenceWithMax(100),
    ): AiPromptVariableRequest = AiPromptVariableRequest(name = name, value = value)

    fun variableInputs(count: Int): List<AiPromptVariableInput> = List(count) { variableInput() }

    fun userTemplate(): String =
        RandomFixture.randomSentenceWithMax(100) + " " +
            AiServerPromptVariable.entries.joinToString(" ") { "{{${it.placeholderName}}}" }

    fun outputFieldInputs(descriptions: Map<AiSummaryOutputField, String> = emptyMap()): List<AiPromptOutputFieldInput> =
        AiSummaryOutputField.entries.map { field ->
            AiPromptOutputFieldInput(field = field, description = descriptions[field] ?: RandomFixture.randomSentenceWithMax(100))
        }

    fun outputFieldInputsFrom(fields: List<AiPromptOutputField>): List<AiPromptOutputFieldInput> =
        fields.map { AiPromptOutputFieldInput(field = it.field, description = it.description) }

    fun outputFieldRequests(): List<AiPromptOutputFieldRequest> =
        outputFieldInputs().map { AiPromptOutputFieldRequest(field = it.field, description = it.description) }

    fun legacyOutputSchema(type: AiProviderType): JsonObject =
        when (type) {
            AiProviderType.OPENAI -> AiSummarySpec.openAiJsonSchema
            AiProviderType.GEMINI -> AiSummarySpec.geminiResponseSchema
            AiProviderType.CLAUDE -> AiSummarySpec.claudeJsonSchema
        }

    fun legacyOutputFields(type: AiProviderType): List<AiPromptOutputField> {
        val root = legacyOutputSchema(type).getValue("properties").jsonObject
        val todos =
            root
                .getValue("todos")
                .jsonObject
                .getValue("items")
                .jsonObject
                .getValue("properties")
                .jsonObject
        return AiSummaryOutputField.entries.map { field ->
            val property = (if (field.path.startsWith("todos[].")) todos else root).getValue(field.path.substringAfterLast('.')).jsonObject
            AiPromptOutputField.create(field = field, description = property.getValue("description").jsonPrimitive.content)
        }
    }

    fun spec(
        systemPrompt: String = RandomFixture.randomSentenceWithMax(100),
        userPromptTemplate: String = userTemplate(),
        variables: List<AiPromptVariable> = listOf(variable()),
        outputFields: List<AiPromptOutputField> = AiPromptOutputField.createAll(outputFieldInputs()),
        type: AiProviderType = AiProviderType.entries.random(),
    ): AiPromptSpec =
        AiPromptSpec(
            id = RandomFixture.randomId(),
            type = type,
            systemPrompt = systemPrompt,
            userPromptTemplate = userPromptTemplate,
            variables = variables,
            outputFields = outputFields,
            updatedAt = RandomFixture.randomPastInstant(),
        )

    fun commonVariables(variables: List<AiPromptVariable> = listOf(variable())): AiCommonPromptVariables =
        AiCommonPromptVariables(variables = variables, updatedAt = RandomFixture.randomPastInstant())

    fun updateRequest(
        systemPrompt: String = RandomFixture.randomSentenceWithMax(100),
        userPromptTemplate: String = userTemplate(),
        variables: List<AiPromptVariableRequest> = listOf(variableRequest()),
        outputFields: List<AiPromptOutputFieldRequest> = outputFieldRequests(),
    ): UpdateAiPromptSpecRequest =
        UpdateAiPromptSpecRequest(
            systemPrompt = systemPrompt,
            userPromptTemplate = userPromptTemplate,
            variables = variables,
            outputFields = outputFields,
        )
}
