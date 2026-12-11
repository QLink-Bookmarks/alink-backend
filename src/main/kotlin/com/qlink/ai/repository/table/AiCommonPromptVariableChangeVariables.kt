package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiPromptVariable
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp

object AiCommonPromptVariableChangeVariables : Table("ai_common_prompt_variable_change_variables") {
    val id = long("id").autoIncrement()
    val changeId = reference("change_id", AiCommonPromptVariableChanges.id, onDelete = ReferenceOption.CASCADE)
    val position = integer("position")
    val name = varchar("name", 50)
    val value = text("value")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex("ai_common_prompt_variable_change_variables_position_unique", changeId, position)
    }
}

fun ResultRow.toAiCommonPromptVariableChangeVariableDomainOrNull(): AiPromptVariable? =
    getOrNull(AiCommonPromptVariableChangeVariables.name)?.let {
        AiPromptVariable.create(name = it, value = this[AiCommonPromptVariableChangeVariables.value])
    }

fun UpdateBuilder<*>.fromAiCommonPromptVariableChangeVariable(
    changeId: Long,
    position: Int,
    variable: AiPromptVariable,
) {
    this[AiCommonPromptVariableChangeVariables.changeId] = changeId
    this[AiCommonPromptVariableChangeVariables.position] = position
    this[AiCommonPromptVariableChangeVariables.name] = variable.name
    this[AiCommonPromptVariableChangeVariables.value] = variable.value
}
