package com.arcalinki.support.fixture

import com.arcalinki.ai.domain.AiProvider
import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.domain.PromptSpec
import com.arcalinki.ai.domain.PromptSpecOutputField
import com.arcalinki.ai.domain.PromptSpecType
import com.arcalinki.ai.domain.PromptVariable
import com.arcalinki.ai.domain.ServerPromptVariable
import com.arcalinki.ai.domain.SummaryOutputField
import com.arcalinki.ai.dto.PromptSpecOutputFieldRequest
import com.arcalinki.ai.dto.PromptSpecQuery
import com.arcalinki.ai.dto.PromptVariableRequest
import com.arcalinki.ai.dto.UpdatePromptSpecRequest
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.PromptSpecOutputFieldRepository
import com.arcalinki.ai.repository.PromptSpecRepository
import com.arcalinki.ai.repository.PromptVariableRepository
import com.arcalinki.ai.repository.table.PromptSpecOutputFields
import com.arcalinki.ai.repository.table.PromptSpecOutputFieldsHistory
import com.arcalinki.ai.repository.table.PromptSpecs
import com.arcalinki.ai.repository.table.PromptSpecsHistory
import com.arcalinki.ai.repository.table.PromptVariablesHistory
import com.arcalinki.ai.repository.table.fromDomain
import com.arcalinki.support.koinGet
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import kotlin.time.Clock
import kotlin.time.Instant

object PromptFixture {
    fun variable(
        name: String = "variable_${RandomFixture.randomId()}",
        value: String = RandomFixture.randomSentenceWithMax(100),
        providerId: Long? = null,
        updatedAt: Instant? = null,
    ): PromptVariable = PromptVariable(providerId = providerId, name = name, value = value, updatedAt = updatedAt)

    fun userTemplate(): String =
        RandomFixture.randomSentenceWithMax(100) + " " +
            ServerPromptVariable.entries
                .joinToString(" ") { "{{${it.placeholderName}}}" }

    fun outputField(
        providerId: Long = RandomFixture.randomId(),
        field: SummaryOutputField =
            SummaryOutputField.entries
                .random(),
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

    fun legacyOutputSchema(type: AiProviderType): JsonObject =
        when (type) {
            AiProviderType.OPENAI -> LegacyAiSummarySpec.openAiJsonSchema
            AiProviderType.GEMINI -> LegacyAiSummarySpec.geminiResponseSchema
            AiProviderType.CLAUDE -> LegacyAiSummarySpec.claudeJsonSchema
        }

    fun legacyOutputFields(
        type: AiProviderType,
        providerId: Long = RandomFixture.randomId(),
        updatedAt: Instant? = null,
    ): List<PromptSpecOutputField> {
        val root =
            legacyOutputSchema(type)
                .getValue("properties")
                .jsonObject
        val actions =
            root
                .getValue("todos")
                .jsonObject
                .getValue("items")
                .jsonObject
                .getValue("properties")
                .jsonObject
        return (SummaryOutputField.entries - SummaryOutputField.SOURCE_ACCESS).map { field ->
            val property =
                (
                    if (field.path.startsWith(
                            "todos[].",
                        )
                    ) {
                        actions
                    } else {
                        root
                    }
                ).getValue(
                    field.path
                        .substringAfterLast('.'),
                ).jsonObject
            outputField(
                providerId = providerId,
                field = field,
                description =
                    property
                        .getValue("description")
                        .jsonPrimitive.content,
                updatedAt = updatedAt,
            )
        }
    }

    fun spec(
        providerId: Long? = RandomFixture.randomId(),
        type: PromptSpecType = PromptSpecType.SYSTEM,
        content: String =
            if (type ==
                PromptSpecType.SYSTEM
            ) {
                RandomFixture.randomSentenceWithMax(100)
            } else {
                userTemplate()
            },
        updatedAt: Instant = RandomFixture.randomPastInstant(),
        id: Long? = null,
        createdAt: Instant? = null,
    ): PromptSpec =
        PromptSpec(
            id = id,
            providerId = providerId,
            type = type,
            content = content,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )

    suspend fun storeSpec(
        adminId: Long,
        type: AiProviderType,
        systemPrompt: String = RandomFixture.randomSentenceWithMax(100),
        userPromptTemplate: String = userTemplate(),
        variables: List<PromptVariable> = emptyList(),
        isActive: Boolean = true,
    ): AiProvider {
        val provider =
            koinGet<AiProviderRepository>().insert(
                AiFixture.createRandomValidAiProvider(type = type, isActive = isActive),
            )
        val providerId = provider.id!!
        val updatedAt = RandomFixture.randomPastInstant()
        val specs = koinGet<PromptSpecRepository>()
        specs.insert(
            spec = spec(providerId = providerId, content = systemPrompt, updatedAt = updatedAt),
            adminId = adminId,
        )
        specs.insert(
            spec =
                spec(
                    providerId = providerId,
                    type = PromptSpecType.USER,
                    content = userPromptTemplate,
                    updatedAt = updatedAt,
                ),
            adminId = adminId,
        )
        val variableRepository = koinGet<PromptVariableRepository>()
        variables.forEach {
            val row = variable(providerId = providerId, name = it.name, value = it.value, updatedAt = updatedAt)
            variableRepository.insert(variable = row, adminId = adminId)
        }
        val fieldRepository = koinGet<PromptSpecOutputFieldRepository>()
        SummaryOutputField.entries.forEach {
            fieldRepository.insert(
                field = outputField(providerId = providerId, field = it, updatedAt = updatedAt),
                adminId = adminId,
            )
        }
        return provider
    }

    fun insertPromptRow(
        providerId: Long?,
        type: PromptSpecType,
        content: String,
        updatedAt: Instant,
    ): Long =
        PromptSpecs.insert {
            it.fromDomain(spec(providerId = providerId, type = type, content = content, updatedAt = updatedAt))
        }[PromptSpecs.id]

    fun insertSeededSummarySpec(
        providerId: Long,
        type: AiProviderType,
    ) {
        val now =
            Clock.System
                .now()
        insertPromptRow(
            providerId = providerId,
            type = PromptSpecType.SYSTEM,
            content = LegacyAiSummarySpec.systemInstruction,
            updatedAt = now,
        )
        insertPromptRow(
            providerId = providerId,
            type = PromptSpecType.USER,
            content = LegacyAiSummarySpec.userPromptTemplate,
            updatedAt = now,
        )
        legacyOutputFields(type = type, providerId = providerId, updatedAt = now).forEach { field ->
            PromptSpecOutputFields.insert { it.fromDomain(field) }
        }
    }

    fun migrateRegisteredProviders() {
        val tx = TransactionManager.current()
        tx.exec(
            "DROP TABLE prompt_specs, prompt_variables, prompt_spec_output_fields, " +
                "prompt_specs_history, prompt_variables_history, prompt_spec_output_fields_history",
        )
        val migration =
            javaClass
                .getResource("/db/migration/V20__prompt_specs.sql")!!
                .readText()
        migration
            .split(';')
            .map(String::trim)
            .filter(String::isNotEmpty)
            .forEach { tx.exec(it) }
    }

    fun promptSpecHistory(providerId: Long): List<ResultRow> =
        PromptSpecsHistory
            .selectAll()
            .where { PromptSpecsHistory.providerId eq providerId }
            .orderBy(PromptSpecsHistory.historyId to SortOrder.ASC)
            .toList()

    fun promptVariableHistory(providerId: Long?): List<ResultRow> =
        PromptVariablesHistory
            .selectAll()
            .where { PromptVariablesHistory.providerId eq providerId }
            .orderBy(PromptVariablesHistory.historyId to SortOrder.ASC)
            .toList()

    fun promptOutputFieldHistory(providerId: Long): List<ResultRow> =
        PromptSpecOutputFieldsHistory
            .selectAll()
            .where { PromptSpecOutputFieldsHistory.providerId eq providerId }
            .orderBy(PromptSpecOutputFieldsHistory.historyId to SortOrder.ASC)
            .toList()

    fun variableRequest(
        name: String = "variable_${RandomFixture.randomId()}",
        value: String = RandomFixture.randomSentenceWithMax(100),
    ): PromptVariableRequest = PromptVariableRequest(name = name, value = value)

    fun outputFieldRequests(): List<PromptSpecOutputFieldRequest> =
        outputFields().map { PromptSpecOutputFieldRequest(field = it.field, description = it.description) }

    fun updateRequestFrom(query: PromptSpecQuery): UpdatePromptSpecRequest =
        updateRequest(
            systemPrompt = query.systemPrompt!!,
            userPromptTemplate = query.userPromptTemplate!!,
            variables =
                query.variables
                    .map { variableRequest(name = it.name, value = it.value) },
            outputFields =
                query.outputDescriptions.map { (field, description) ->
                    PromptSpecOutputFieldRequest(field = field, description = description)
                },
        )

    fun updateRequest(
        systemPrompt: String = RandomFixture.randomSentenceWithMax(100),
        userPromptTemplate: String = userTemplate(),
        variables: List<PromptVariableRequest> = listOf(variableRequest()),
        outputFields: List<PromptSpecOutputFieldRequest> = outputFieldRequests(),
    ): UpdatePromptSpecRequest =
        UpdatePromptSpecRequest(
            systemPrompt = systemPrompt,
            userPromptTemplate = userPromptTemplate,
            variables = variables,
            outputFields = outputFields,
        )
}
