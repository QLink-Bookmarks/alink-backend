package com.qlink.support.fixture

import com.qlink.ai.client.AiSummarySpec
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.PromptSpecOutputFieldInput
import com.qlink.ai.domain.PromptSpecType
import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.domain.PromptVariableInput
import com.qlink.ai.domain.ServerPromptVariable
import com.qlink.ai.domain.SummaryOutputField
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Instant

object PromptFixture {
    fun variableInput(
        name: String = "variable_${RandomFixture.randomId()}",
        value: String = RandomFixture.randomSentenceWithMax(100),
    ): PromptVariableInput = PromptVariableInput(name = name, value = value)

    fun variable(
        name: String = "variable_${RandomFixture.randomId()}",
        value: String = RandomFixture.randomSentenceWithMax(100),
        providerId: Long? = null,
        updatedAt: Instant? = null,
    ): PromptVariable = PromptVariable(providerId = providerId, name = name, value = value, updatedAt = updatedAt)

    fun userTemplate(): String =
        RandomFixture.randomSentenceWithMax(100) + " " +
            ServerPromptVariable.entries.joinToString(" ") { "{{${it.placeholderName}}}" }

    fun outputField(
        providerId: Long = RandomFixture.randomId(),
        field: SummaryOutputField = SummaryOutputField.entries.random(),
        description: String = RandomFixture.randomSentenceWithMax(100),
        updatedAt: Instant? = null,
    ): PromptSpecOutputField =
        PromptSpecOutputField(providerId = providerId, field = field, description = description, updatedAt = updatedAt)

    fun outputFields(
        providerId: Long = RandomFixture.randomId(),
        descriptions: Map<SummaryOutputField, String> = emptyMap(),
    ): List<PromptSpecOutputField> =
        SummaryOutputField.entries.map { field ->
            outputField(
                providerId = providerId,
                field = field,
                description = descriptions[field] ?: RandomFixture.randomSentenceWithMax(100),
            )
        }

    fun outputFieldInputs(): List<PromptSpecOutputFieldInput> =
        outputFields().map { PromptSpecOutputFieldInput(field = it.field, description = it.description) }

    fun legacyOutputSchema(type: AiProviderType): JsonObject =
        when (type) {
            AiProviderType.OPENAI -> AiSummarySpec.openAiJsonSchema
            AiProviderType.GEMINI -> AiSummarySpec.geminiResponseSchema
            AiProviderType.CLAUDE -> AiSummarySpec.claudeJsonSchema
        }

    fun legacyOutputFields(type: AiProviderType): List<PromptSpecOutputField> {
        val providerId = RandomFixture.randomId()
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
            outputField(providerId = providerId, field = field, description = property.getValue("description").jsonPrimitive.content)
        }
    }

    fun spec(
        providerId: Long? = RandomFixture.randomId(),
        type: PromptSpecType = PromptSpecType.SYSTEM,
        content: String = if (type == PromptSpecType.SYSTEM) RandomFixture.randomSentenceWithMax(100) else userTemplate(),
        updatedAt: Instant = RandomFixture.randomPastInstant(),
    ): PromptSpec = PromptSpec(providerId = providerId, type = type, content = content, updatedAt = updatedAt)
}
