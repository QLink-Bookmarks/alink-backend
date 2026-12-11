package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiPromptSpec
import com.qlink.ai.domain.AiPromptVariable
import com.qlink.ai.domain.AiProviderType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object AiPromptSpecs : Table("ai_prompt_specs") {
    val id = long("id").autoIncrement()
    val type = enumerationByName<AiProviderType>("type", 10)
    val systemPrompt = text("system_prompt")
    val userPromptTemplate = text("user_prompt_template")
    val outputSchema = text("output_schema")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex("ai_prompt_specs_type_unique", type)
    }
}

fun ResultRow.toAiPromptSpecDomain(variables: List<AiPromptVariable>): AiPromptSpec =
    AiPromptSpec(
        id = this[AiPromptSpecs.id],
        type = this[AiPromptSpecs.type],
        systemPrompt = this[AiPromptSpecs.systemPrompt],
        userPromptTemplate = this[AiPromptSpecs.userPromptTemplate],
        variables = variables,
        outputSchema = this[AiPromptSpecs.outputSchema],
        updatedAt = this[AiPromptSpecs.updatedAt].toKotlinInstant(),
    )

fun UpdateBuilder<*>.fromDomain(spec: AiPromptSpec) {
    this[AiPromptSpecs.systemPrompt] = spec.systemPrompt
    this[AiPromptSpecs.userPromptTemplate] = spec.userPromptTemplate
    this[AiPromptSpecs.outputSchema] = spec.outputSchema
    this[AiPromptSpecs.updatedAt] = spec.updatedAt.toJavaInstant()
}
