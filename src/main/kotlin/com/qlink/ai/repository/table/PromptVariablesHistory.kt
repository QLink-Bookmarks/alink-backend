package com.qlink.ai.repository.table

import com.qlink.ai.domain.PromptVariableHistory
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object PromptVariablesHistory : Table("prompt_variables_history") {
    val historyId = long("history_id").autoIncrement()
    val adminId = long("admin_id").nullable()
    val id = long("id")
    val providerId = long("provider_id").nullable()
    val name = varchar("name", 50)
    val value = text("value")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(historyId)
}

fun ResultRow.toPromptVariableHistory(): PromptVariableHistory =
    PromptVariableHistory(
        historyId = this[PromptVariablesHistory.historyId],
        adminId = this[PromptVariablesHistory.adminId],
        id = this[PromptVariablesHistory.id],
        providerId = this[PromptVariablesHistory.providerId],
        name = this[PromptVariablesHistory.name],
        value = this[PromptVariablesHistory.value],
        createdAt = this[PromptVariablesHistory.createdAt].toKotlinInstant(),
        updatedAt = this[PromptVariablesHistory.updatedAt].toKotlinInstant(),
    )

fun UpdateBuilder<*>.fromSavedPromptVariable(
    row: ResultRow,
    adminId: Long,
    updatedAt: Instant? = null,
) {
    this[PromptVariablesHistory.adminId] = adminId
    this[PromptVariablesHistory.id] = row[PromptVariables.id]
    this[PromptVariablesHistory.providerId] = row[PromptVariables.providerId]
    this[PromptVariablesHistory.name] = row[PromptVariables.name]
    this[PromptVariablesHistory.value] = row[PromptVariables.value]
    this[PromptVariablesHistory.createdAt] = row[PromptVariables.createdAt]
    this[PromptVariablesHistory.updatedAt] = updatedAt?.toJavaInstant() ?: row[PromptVariables.updatedAt]
}
