package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiPromptOutputField
import com.qlink.ai.domain.AiSummaryOutputField
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.Instant
import kotlin.time.toJavaInstant

object AiPromptSpecOutputFields : Table("ai_prompt_spec_output_fields") {
    val id = long("id").autoIncrement()
    val promptSpecId = reference("prompt_spec_id", AiPromptSpecs.id, onDelete = ReferenceOption.CASCADE)
    val field = enumerationByName<AiSummaryOutputField>("field", 20)
    val description = text("description")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex("ai_prompt_spec_output_fields_field_unique", promptSpecId, field)
    }
}

fun ResultRow.toAiPromptSpecOutputFieldDomainOrNull(): AiPromptOutputField? =
    getOrNull(AiPromptSpecOutputFields.field)?.let {
        AiPromptOutputField.create(field = it, description = this[AiPromptSpecOutputFields.description])
    }

fun UpdateBuilder<*>.fromDomain(
    promptSpecId: Long,
    outputField: AiPromptOutputField,
    updatedAt: Instant,
) {
    this[AiPromptSpecOutputFields.promptSpecId] = promptSpecId
    this[AiPromptSpecOutputFields.field] = outputField.field
    this[AiPromptSpecOutputFields.description] = outputField.description
    this[AiPromptSpecOutputFields.updatedAt] = updatedAt.toJavaInstant()
}
