package com.qlink.ai.repository.table

import com.qlink.ai.domain.PromptSpecHistory
import com.qlink.ai.domain.PromptSpecType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.toKotlinInstant

object PromptSpecsHistory : Table("prompt_specs_history") {
    val historyId = long("history_id").autoIncrement()
    val adminId = long("admin_id").nullable()
    val id = long("id")
    val providerId = long("provider_id").nullable()
    val type = enumerationByName<PromptSpecType>("type", 10)
    val content = text("content")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(historyId)
}

fun ResultRow.toPromptSpecHistory(): PromptSpecHistory =
    PromptSpecHistory(
        historyId = this[PromptSpecsHistory.historyId],
        adminId = this[PromptSpecsHistory.adminId],
        id = this[PromptSpecsHistory.id],
        providerId = this[PromptSpecsHistory.providerId],
        type = this[PromptSpecsHistory.type],
        content = this[PromptSpecsHistory.content],
        createdAt = this[PromptSpecsHistory.createdAt].toKotlinInstant(),
        updatedAt = this[PromptSpecsHistory.updatedAt].toKotlinInstant(),
    )

fun UpdateBuilder<*>.fromSavedPromptSpec(
    row: ResultRow,
    adminId: Long,
) {
    this[PromptSpecsHistory.adminId] = adminId
    this[PromptSpecsHistory.id] = row[PromptSpecs.id]
    this[PromptSpecsHistory.providerId] = row[PromptSpecs.providerId]
    this[PromptSpecsHistory.type] = row[PromptSpecs.type]
    this[PromptSpecsHistory.content] = row[PromptSpecs.content]
    this[PromptSpecsHistory.createdAt] = row[PromptSpecs.createdAt]
    this[PromptSpecsHistory.updatedAt] = row[PromptSpecs.updatedAt]
}
