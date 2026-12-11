package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiPromptVariable
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.Instant
import kotlin.time.toJavaInstant

object AiPromptVariables : Table("ai_prompt_variables") {
    val id = long("id").autoIncrement()
    val promptSpecId = reference("prompt_spec_id", AiPromptSpecs.id, onDelete = ReferenceOption.CASCADE)
    val position = integer("position")
    val name = varchar("name", 50)
    val value = text("value")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex("ai_prompt_variables_name_unique", promptSpecId, name)
        uniqueIndex("ai_prompt_variables_position_unique", promptSpecId, position)
    }
}

fun ResultRow.toAiPromptVariableDomainOrNull(): AiPromptVariable? =
    getOrNull(AiPromptVariables.name)?.let { AiPromptVariable.create(name = it, value = this[AiPromptVariables.value]) }

fun UpdateBuilder<*>.fromDomain(
    promptSpecId: Long,
    position: Int,
    variable: AiPromptVariable,
    updatedAt: Instant,
) {
    this[AiPromptVariables.promptSpecId] = promptSpecId
    this[AiPromptVariables.position] = position
    this[AiPromptVariables.name] = variable.name
    this[AiPromptVariables.value] = variable.value
    this[AiPromptVariables.createdAt] = updatedAt.toJavaInstant()
    this[AiPromptVariables.updatedAt] = updatedAt.toJavaInstant()
}
