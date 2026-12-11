package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiPromptVariable
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.Instant
import kotlin.time.toJavaInstant

object AiCommonPromptVariablesRows : Table("ai_common_prompt_variables") {
    val id = long("id").autoIncrement()
    val position = integer("position")
    val name = varchar("name", 50)
    val value = text("value")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex("ai_common_prompt_variables_name_unique", name)
        uniqueIndex("ai_common_prompt_variables_position_unique", position)
    }
}

fun ResultRow.toAiCommonPromptVariableDomainOrNull(): AiPromptVariable? =
    getOrNull(AiCommonPromptVariablesRows.name)?.let {
        AiPromptVariable.create(name = it, value = this[AiCommonPromptVariablesRows.value])
    }

fun UpdateBuilder<*>.fromDomain(
    position: Int,
    variable: AiPromptVariable,
    updatedAt: Instant,
) {
    this[AiCommonPromptVariablesRows.position] = position
    this[AiCommonPromptVariablesRows.name] = variable.name
    this[AiCommonPromptVariablesRows.value] = variable.value
    this[AiCommonPromptVariablesRows.createdAt] = updatedAt.toJavaInstant()
    this[AiCommonPromptVariablesRows.updatedAt] = updatedAt.toJavaInstant()
}
