package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiPromptOutputField
import com.qlink.ai.domain.AiSummaryOutputField
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp

object AiPromptSpecChangeOutputFields : Table("ai_prompt_spec_change_output_fields") {
    val id = long("id").autoIncrement()
    val changeId = reference("change_id", AiPromptSpecChanges.id, onDelete = ReferenceOption.CASCADE)
    val field = enumerationByName<AiSummaryOutputField>("field", 20)
    val description = text("description")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex("ai_prompt_spec_change_output_fields_field_unique", changeId, field)
    }
}

fun ResultRow.toAiPromptSpecChangeOutputFieldDomainOrNull(): AiPromptOutputField? =
    getOrNull(AiPromptSpecChangeOutputFields.field)?.let {
        AiPromptOutputField.create(field = it, description = this[AiPromptSpecChangeOutputFields.description])
    }

fun UpdateBuilder<*>.fromDomain(
    changeId: Long,
    outputField: AiPromptOutputField,
) {
    this[AiPromptSpecChangeOutputFields.changeId] = changeId
    this[AiPromptSpecChangeOutputFields.field] = outputField.field
    this[AiPromptSpecChangeOutputFields.description] = outputField.description
}
