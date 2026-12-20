package com.arcalinki.ai.repository.table

import com.arcalinki.ai.domain.PromptSpecOutputField
import com.arcalinki.ai.domain.SummaryOutputField
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import org.jetbrains.exposed.v1.jdbc.selectAll
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object PromptSpecOutputFields : Table("prompt_spec_output_fields") {
    val id = long("id").autoIncrement()
    val providerId = reference("provider_id", AiProviders.id, onDelete = ReferenceOption.CASCADE)
    val field =
        varchar(
            "field",
            20,
        ).transform(wrap = SummaryOutputField::fromStored, unwrap = SummaryOutputField::value)
    val description = text("description")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)
}

fun PromptSpecOutputFields.selectLatestOutputFields() =
    selectAll()
        .withDistinctOn(providerId to SortOrder.ASC, field to SortOrder.ASC)
        .orderBy(id to SortOrder.DESC)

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
    value.updatedAt
        ?.let { this[PromptSpecOutputFields.updatedAt] = it.toJavaInstant() }
}
