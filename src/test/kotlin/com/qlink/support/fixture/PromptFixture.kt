package com.qlink.support.fixture

import com.qlink.ai.client.AiSummarySpec
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.CommonPromptVariables
import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.PromptSpecOutputFieldInput
import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.domain.PromptVariableInput
import com.qlink.ai.domain.ServerPromptVariable
import com.qlink.ai.domain.SummaryOutputField
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object PromptFixture {
    fun variableInput(
        name: String = "variable_${RandomFixture.randomId()}",
        value: String = RandomFixture.randomSentenceWithMax(100),
    ): PromptVariableInput = PromptVariableInput(name = name, value = value)

    fun variable(
        name: String = "variable_${RandomFixture.randomId()}",
        value: String = RandomFixture.randomSentenceWithMax(100),
    ): PromptVariable = PromptVariable.create(name = name, value = value)

    fun variableInputs(count: Int): List<PromptVariableInput> = List(count) { variableInput() }

    fun userTemplate(): String =
        RandomFixture.randomSentenceWithMax(100) + " " +
            ServerPromptVariable.entries.joinToString(" ") { "{{${it.placeholderName}}}" }

    fun outputFieldInputs(descriptions: Map<SummaryOutputField, String> = emptyMap()): List<PromptSpecOutputFieldInput> =
        SummaryOutputField.entries.map { field ->
            PromptSpecOutputFieldInput(field = field, description = descriptions[field] ?: RandomFixture.randomSentenceWithMax(100))
        }

    fun outputFieldInputsFrom(fields: List<PromptSpecOutputField>): List<PromptSpecOutputFieldInput> =
        fields.map { PromptSpecOutputFieldInput(field = it.field, description = it.description) }

    fun legacyOutputSchema(type: AiProviderType): JsonObject =
        when (type) {
            AiProviderType.OPENAI -> AiSummarySpec.openAiJsonSchema
            AiProviderType.GEMINI -> AiSummarySpec.geminiResponseSchema
            AiProviderType.CLAUDE -> AiSummarySpec.claudeJsonSchema
        }

    fun legacyOutputFields(type: AiProviderType): List<PromptSpecOutputField> {
        val root = legacyOutputSchema(type).getValue("properties").jsonObject
        val todos =
            root
                .getValue("todos")
                .jsonObject
                .getValue("items")
                .jsonObject
                .getValue("properties")
                .jsonObject
        return SummaryOutputField.entries.map { field ->
            val property = (if (field.path.startsWith("todos[].")) todos else root).getValue(field.path.substringAfterLast('.')).jsonObject
            PromptSpecOutputField.create(field = field, description = property.getValue("description").jsonPrimitive.content)
        }
    }

    fun spec(
        systemPrompt: String = RandomFixture.randomSentenceWithMax(100),
        userPromptTemplate: String = userTemplate(),
        variables: List<PromptVariable> = listOf(variable()),
        outputFields: List<PromptSpecOutputField> = PromptSpecOutputField.createAll(outputFieldInputs()),
        type: AiProviderType = AiProviderType.entries.random(),
        providerId: Long = RandomFixture.randomId(),
    ): PromptSpec =
        PromptSpec(
            providerId = providerId,
            type = type,
            systemPrompt = systemPrompt,
            userPromptTemplate = userPromptTemplate,
            variables = variables,
            outputFields = outputFields,
            updatedAt = RandomFixture.randomPastInstant(),
        )

    fun commonVariables(variables: List<PromptVariable> = listOf(variable())): CommonPromptVariables =
        CommonPromptVariables(variables = variables, updatedAt = RandomFixture.randomPastInstant())
}
