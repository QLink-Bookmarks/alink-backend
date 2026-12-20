package com.arcalinki.ai.repository.table

import com.arcalinki.ai.domain.SummaryOutputField
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp

object PromptSpecOutputFieldsHistory : Table("prompt_spec_output_fields_history") {
    val historyId = long("history_id").autoIncrement()
    val adminId = long("admin_id").nullable()
    val id = long("id")
    val providerId = long("provider_id")
    val field =
        varchar(
            "field",
            20,
        ).transform(wrap = SummaryOutputField::fromStored, unwrap = SummaryOutputField::value)
    val description = text("description")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(historyId)
}

fun UpdateBuilder<*>.fromSavedPromptSpecOutputField(
    row: ResultRow,
    adminId: Long,
) {
    this[PromptSpecOutputFieldsHistory.adminId] = adminId
    this[PromptSpecOutputFieldsHistory.id] = row[PromptSpecOutputFields.id]
    this[PromptSpecOutputFieldsHistory.providerId] = row[PromptSpecOutputFields.providerId]
    this[PromptSpecOutputFieldsHistory.field] = row[PromptSpecOutputFields.field]
    this[PromptSpecOutputFieldsHistory.description] = row[PromptSpecOutputFields.description]
    this[PromptSpecOutputFieldsHistory.createdAt] = row[PromptSpecOutputFields.createdAt]
    this[PromptSpecOutputFieldsHistory.updatedAt] = row[PromptSpecOutputFields.updatedAt]
}
