package com.qlink.ai.repository.table

import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.SummaryOutputField
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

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

fun ResultRow.toPromptSpecOutputFieldDomain(): PromptSpecOutputField =
    PromptSpecOutputField(
        id = this[PromptSpecOutputFields.id],
        providerId = this[PromptSpecOutputFields.providerId],
        field = this[PromptSpecOutputFields.field],
        description = this[PromptSpecOutputFields.description],
        createdAt = this[PromptSpecOutputFields.createdAt].toKotlinInstant(),
        updatedAt = this[PromptSpecOutputFields.updatedAt].toKotlinInstant(),
    )

fun UpdateBuilder<*>.fromDomain(value: PromptSpecOutputField) {
    this[PromptSpecOutputFields.providerId] = value.providerId
    this[PromptSpecOutputFields.field] = value.field
    this[PromptSpecOutputFields.description] = value.description
    value.updatedAt?.let { this[PromptSpecOutputFields.updatedAt] = it.toJavaInstant() }
}
