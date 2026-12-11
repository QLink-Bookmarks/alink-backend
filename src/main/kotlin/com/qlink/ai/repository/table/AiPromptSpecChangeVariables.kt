package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiPromptVariable
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp

object AiPromptSpecChangeVariables : Table("ai_prompt_spec_change_variables") {
    val id = long("id").autoIncrement()
    val changeId = reference("change_id", AiPromptSpecChanges.id, onDelete = ReferenceOption.CASCADE)
    val position = integer("position")
    val name = varchar("name", 50)
    val value = text("value")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex("ai_prompt_spec_change_variables_position_unique", changeId, position)
    }
}

fun ResultRow.toAiPromptSpecChangeVariableDomainOrNull(): AiPromptVariable? =
    getOrNull(AiPromptSpecChangeVariables.name)?.let {
        AiPromptVariable.create(name = it, value = this[AiPromptSpecChangeVariables.value])
    }

fun UpdateBuilder<*>.fromAiPromptSpecChangeVariable(
    changeId: Long,
    position: Int,
    variable: AiPromptVariable,
) {
    this[AiPromptSpecChangeVariables.changeId] = changeId
    this[AiPromptSpecChangeVariables.position] = position
    this[AiPromptSpecChangeVariables.name] = variable.name
    this[AiPromptSpecChangeVariables.value] = variable.value
}
