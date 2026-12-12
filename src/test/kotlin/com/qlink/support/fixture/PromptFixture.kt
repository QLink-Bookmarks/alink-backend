package com.qlink.support.fixture

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.CommonPromptVariables
import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.PromptSpecOutputFieldInput
import com.qlink.ai.domain.PromptSpecType
import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.domain.PromptVariableInput
import com.qlink.ai.domain.ServerPromptVariable
import com.qlink.ai.domain.SummaryOutputField
import com.qlink.ai.dto.PromptSpecOutputFieldRequest
import com.qlink.ai.dto.PromptVariableRequest
import com.qlink.ai.dto.UpdatePromptSpecRequest
import com.qlink.ai.repository.AiProviderRepository
import com.qlink.ai.repository.PromptSpecOutputFieldRepository
import com.qlink.ai.repository.PromptSpecRepository
import com.qlink.ai.repository.PromptVariableRepository
import com.qlink.ai.repository.table.PromptSpecOutputFields
import com.qlink.ai.repository.table.PromptSpecOutputFieldsHistory
import com.qlink.ai.repository.table.PromptSpecs
import com.qlink.ai.repository.table.PromptSpecsHistory
import com.qlink.ai.repository.table.PromptVariablesHistory
import com.qlink.ai.repository.table.fromPromptSpec
import com.qlink.ai.repository.table.fromPromptSpecOutputField
import com.qlink.support.koinGet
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
    fun variableInput(
        name: String = "variable_${RandomFixture.randomId()}",
        value: String = RandomFixture.randomSentenceWithMax(100),
    ): PromptVariableInput = PromptVariableInput(name = name, value = value)

    fun variable(
        name: String = "variable_${RandomFixture.randomId()}",
        value: String = RandomFixture.randomSentenceWithMax(100),
    ): PromptVariable = PromptVariable.create(name = name, value = value)

    fun variableRequest(
        name: String = "variable_${RandomFixture.randomId()}",
        value: String = RandomFixture.randomSentenceWithMax(100),
    ): PromptVariableRequest = PromptVariableRequest(name = name, value = value)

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

    fun outputFieldRequests(): List<PromptSpecOutputFieldRequest> =
        outputFieldInputs().map { PromptSpecOutputFieldRequest(field = it.field, description = it.description) }

    fun legacyOutputSchema(type: AiProviderType): JsonObject =
        when (type) {
            AiProviderType.OPENAI -> LegacyAiSummarySpec.openAiJsonSchema
            AiProviderType.GEMINI -> LegacyAiSummarySpec.geminiResponseSchema
            AiProviderType.CLAUDE -> LegacyAiSummarySpec.claudeJsonSchema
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

    suspend fun storeSpec(
        adminId: Long,
        type: AiProviderType,
        systemPrompt: String = RandomFixture.randomSentenceWithMax(100),
        userPromptTemplate: String = userTemplate(),
        variables: List<PromptVariable> = emptyList(),
        isActive: Boolean = true,
    ): PromptSpec {
        val provider = koinGet<AiProviderRepository>().insert(AiFixture.createRandomValidAiProvider(type = type, isActive = isActive))
        val spec =
            spec(
                providerId = provider.id!!,
                type = type,
                systemPrompt = systemPrompt,
                userPromptTemplate = userPromptTemplate,
                variables = variables,
            )
        val specs = koinGet<PromptSpecRepository>()
        val updatedAt = specs.save(spec = spec, adminId = adminId)
        koinGet<PromptVariableRepository>().replace(
            providerId = spec.providerId,
            variables = variables,
            updatedAt = updatedAt,
            adminId = adminId,
        )
        koinGet<PromptSpecOutputFieldRepository>().replace(
            providerId = spec.providerId,
            fields = spec.outputFields,
            updatedAt = updatedAt,
            adminId = adminId,
        )
        return specs.findByProviderId(spec.providerId)!!
    }

    fun insertPromptRow(
        providerId: Long,
        type: PromptSpecType,
        content: String,
        updatedAt: Instant,
    ): Long =
        PromptSpecs.insert {
            it.fromPromptSpec(providerId = providerId, type = type, content = content, updatedAt = updatedAt)
        }[PromptSpecs.id]

    fun insertSeededSummarySpec(
        providerId: Long,
        type: AiProviderType,
    ) {
        val now = Clock.System.now()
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
        legacyOutputFields(type).forEach { field ->
            PromptSpecOutputFields.insert { it.fromPromptSpecOutputField(providerId = providerId, value = field, updatedAt = now) }
        }
    }

    fun migrateRegisteredProviders() {
        val tx = TransactionManager.current()
        tx.exec(
            "DROP TABLE prompt_specs, prompt_variables, prompt_spec_output_fields, " +
                "prompt_specs_history, prompt_variables_history, prompt_spec_output_fields_history",
        )
        val migration = javaClass.getResource("/db/migration/V20__prompt_specs.sql")!!.readText()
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

    fun commonVariables(variables: List<PromptVariable> = listOf(variable())): CommonPromptVariables =
        CommonPromptVariables(variables = variables, updatedAt = RandomFixture.randomPastInstant())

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
