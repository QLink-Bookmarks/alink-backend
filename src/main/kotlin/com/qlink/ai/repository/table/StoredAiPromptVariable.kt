package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiPromptVariable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class StoredAiPromptVariable(
    val name: String,
    val value: String,
)

internal fun encodeAiPromptVariables(variables: List<AiPromptVariable>): String =
    Json.encodeToString(variables.map { StoredAiPromptVariable(name = it.name, value = it.value) })

internal fun decodeAiPromptVariables(encoded: String): List<AiPromptVariable> =
    Json.decodeFromString<List<StoredAiPromptVariable>>(encoded).map { AiPromptVariable.create(name = it.name, value = it.value) }
