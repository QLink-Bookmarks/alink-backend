package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiPromptVariable
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder

object AiPromptVariables : Table("ai_prompt_variables") {
    val promptSpecId = reference("prompt_spec_id", AiPromptSpecs.id, onDelete = ReferenceOption.CASCADE)
    val position = integer("position")
    val name = varchar("name", 50)
    val value = text("value")

    override val primaryKey = PrimaryKey(promptSpecId, position)

    init {
        uniqueIndex("ai_prompt_variables_name_unique", promptSpecId, name)
    }
}

fun ResultRow.toAiPromptVariableDomainOrNull(): AiPromptVariable? =
    getOrNull(AiPromptVariables.name)?.let { AiPromptVariable.create(name = it, value = this[AiPromptVariables.value]) }

fun UpdateBuilder<*>.fromDomain(
    promptSpecId: Long,
    position: Int,
    variable: AiPromptVariable,
) {
    this[AiPromptVariables.promptSpecId] = promptSpecId
    this[AiPromptVariables.position] = position
    this[AiPromptVariables.name] = variable.name
    this[AiPromptVariables.value] = variable.value
}
