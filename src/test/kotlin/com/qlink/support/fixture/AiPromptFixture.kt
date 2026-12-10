package com.qlink.support.fixture

import com.qlink.ai.domain.AiCommonPromptVariables
import com.qlink.ai.domain.AiPromptSpec
import com.qlink.ai.domain.AiPromptVariable
import com.qlink.ai.domain.AiPromptVariableInput
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.AiServerPromptVariable
import com.qlink.ai.dto.AiPromptVariableRequest
import com.qlink.ai.dto.UpdateAiPromptSpecRequest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

object AiPromptFixture {
    private val prettyJson = Json { prettyPrint = true }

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

    fun schema(
        withoutRoot: String? = null,
        withoutTodo: String? = null,
        pretty: Boolean = false,
    ): String {
        val schema =
            buildJsonObject {
                putJsonObject("properties") {
                    listOf("id", "title", "summary", "folderId", "tags").filterNot { it == withoutRoot }.forEach { name ->
                        putJsonObject(name) { put("description", RandomFixture.randomSentenceWithMax(100)) }
                    }
                    putJsonObject("todos") {
                        putJsonObject("items") {
                            putJsonObject("properties") {
                                listOf("title", "reminderAt").filterNot { it == withoutTodo }.forEach { name ->
                                    putJsonObject(name) { put("description", RandomFixture.randomSentenceWithMax(100)) }
                                }
                            }
                        }
                    }
                }
            }
        return if (pretty) prettyJson.encodeToString(JsonObject.serializer(), schema) else schema.toString()
    }

    fun spec(
        systemPrompt: String = RandomFixture.randomSentenceWithMax(100),
        userPromptTemplate: String = userTemplate(),
        variables: List<AiPromptVariable> = listOf(variable()),
        outputSchema: String = schema(),
    ): AiPromptSpec =
        AiPromptSpec(
            id = RandomFixture.randomId(),
            type = AiProviderType.entries.random(),
            systemPrompt = systemPrompt,
            userPromptTemplate = userPromptTemplate,
            variables = variables,
            outputSchema = outputSchema,
            updatedAt = RandomFixture.randomPastInstant(),
        )

    fun commonVariables(variables: List<AiPromptVariable> = listOf(variable())): AiCommonPromptVariables =
        AiCommonPromptVariables(variables = variables, updatedAt = RandomFixture.randomPastInstant())

    fun updateRequest(
        systemPrompt: String = RandomFixture.randomSentenceWithMax(100),
        userPromptTemplate: String = userTemplate(),
        variables: List<AiPromptVariableRequest> = listOf(variableRequest()),
        outputSchema: String = schema(),
    ): UpdateAiPromptSpecRequest =
        UpdateAiPromptSpecRequest(
            systemPrompt = systemPrompt,
            userPromptTemplate = userPromptTemplate,
            variables = variables,
            outputSchema = outputSchema,
        )
}
