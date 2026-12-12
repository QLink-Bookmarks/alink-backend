package com.qlink.ai.repository.table

import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.SummaryOutputField
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.Instant
import kotlin.time.toJavaInstant

object PromptSpecOutputFields : Table("prompt_spec_output_fields") {
    val id = long("id").autoIncrement()
    val providerId = long("provider_id")
    val field = enumerationByName<SummaryOutputField>("field", 20)
    val description = text("description")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex("prompt_spec_output_fields_provider_field_unique", providerId, field)
    }
}

fun ResultRow.toPromptSpecOutputFieldOrNull(): PromptSpecOutputField? =
    getOrNull(PromptSpecOutputFields.field)?.let {
        PromptSpecOutputField.create(field = it, description = this[PromptSpecOutputFields.description])
    }

fun UpdateBuilder<*>.fromPromptSpecOutputField(
    providerId: Long,
    value: PromptSpecOutputField,
    updatedAt: Instant,
) {
    this[PromptSpecOutputFields.providerId] = providerId
    this[PromptSpecOutputFields.field] = value.field
    this[PromptSpecOutputFields.description] = value.description
    this[PromptSpecOutputFields.updatedAt] = updatedAt.toJavaInstant()
}
