package com.qlink.ai.repository.table

import com.qlink.ai.domain.PromptVariable
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.Instant
import kotlin.time.toJavaInstant

object PromptVariables : Table("prompt_variables") {
    val id = long("id").autoIncrement()
    val providerId = long("provider_id").nullable()
    val name = varchar("name", 50)
    val value = text("value")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex("prompt_variables_provider_name_unique", providerId, name)
    }
}

fun ResultRow.toPromptVariableOrNull(): PromptVariable? =
    getOrNull(PromptVariables.name)?.let { PromptVariable.create(name = it, value = this[PromptVariables.value]) }

fun UpdateBuilder<*>.fromPromptVariable(
    providerId: Long?,
    value: PromptVariable,
    updatedAt: Instant,
) {
    this[PromptVariables.providerId] = providerId
    this[PromptVariables.name] = value.name
    this[PromptVariables.value] = value.value
    this[PromptVariables.updatedAt] = updatedAt.toJavaInstant()
}
