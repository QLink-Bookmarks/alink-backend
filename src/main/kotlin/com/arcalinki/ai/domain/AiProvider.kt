package com.arcalinki.ai.domain

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireTrue
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.time.Instant

class AiProvider(
    val id: Long? = null,
    val type: AiProviderType,
    val baseUrl: String,
    val activeAt: Instant? = null,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
) {
    val isActive: Boolean
        get() = activeAt != null

    fun changeBaseUrl(
        baseUrl: String,
        now: Instant,
    ): AiProvider {
        type
            .isAllowedBaseUrl(baseUrl)
            .requireTrue(ErrorCode.AI_PROVIDER_BASE_URL_INVALID)
        return AiProvider(
            id = id,
            type = type,
            baseUrl = baseUrl.trimEnd('/'),
            activeAt = activeAt,
            createdAt = createdAt,
            updatedAt = now,
        )
    }

    fun changeActive(
        isActive: Boolean,
        isExecutable: Boolean,
        now: Instant,
    ): AiProvider {
        if (this.isActive == isActive) return this
        (!isActive || isExecutable).requireTrue(ErrorCode.AI_PROVIDER_CLIENT_MISSING)
        return AiProvider(
            id = id,
            type = type,
            baseUrl = baseUrl,
            activeAt = now.takeIf { isActive },
            createdAt = createdAt,
            updatedAt = now,
        )
    }

    fun validateActive() {
        isActive.requireTrue(ErrorCode.AI_PROVIDER_INACTIVE)
    }

    fun renderOutputSchema(outputFields: List<PromptSpecOutputField>): String =
        buildJsonObject { putOutputObject(outputFields = outputFields, parent = null) }.toString()

    private fun JsonObjectBuilder.putOutputObject(
        outputFields: List<PromptSpecOutputField>,
        parent: SummaryOutputField?,
    ) {
        val fields =
            outputFields
                .filter { it.field.parent == parent }
                .sortedBy { it.field }
        put("type", "object")
        if (type != AiProviderType.GEMINI) put("additionalProperties", false)
        putJsonObject("properties") {
            fields.forEach { outputField ->
                putJsonObject(
                    outputField.field.propertyName,
                ) { putOutputField(outputField = outputField, outputFields = outputFields) }
            }
        }
        putJsonArray("required") { fields.forEach { add(it.field.propertyName) } }
    }

    private fun JsonObjectBuilder.putOutputField(
        outputField: PromptSpecOutputField,
        outputFields: List<PromptSpecOutputField>,
    ) {
        val field = outputField.field
        val fieldType = field.type(type)
        if (field.isNullable()) {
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
        field.format
            ?.let { put("format", it) }
        if (field.allowedValues
                .isNotEmpty()
        ) {
            putJsonArray("enum") {
                field.allowedValues
                    .forEach { add(it) }
            }
        }
        if (outputField.description
                .isNotEmpty()
        ) {
            put("description", outputField.description)
        }
        when (fieldType) {
            OutputFieldType.STRING_ARRAY -> {
                putJsonObject("items") { put("type", "string") }
            }

            OutputFieldType.OBJECT_ARRAY -> {
                putJsonObject(
                    "items",
                ) { putOutputObject(outputFields = outputFields, parent = field) }
            }

            else -> {
                Unit
            }
        }
    }

    companion object {
        fun create(
            type: AiProviderType,
            baseUrl: String,
        ): AiProvider {
            type
                .isAllowedBaseUrl(baseUrl)
                .requireTrue(ErrorCode.AI_PROVIDER_BASE_URL_INVALID)
            return AiProvider(type = type, baseUrl = baseUrl.trimEnd('/'))
        }
    }
}
