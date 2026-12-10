package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiCommonPromptVariables
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object AiCommonPromptVariablesRows : Table("ai_common_prompt_variables") {
    const val SINGLETON_ID = 1L
    val id = long("id")
    val variables = text("variables")
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)
}

fun ResultRow.toAiCommonPromptVariablesDomain(): AiCommonPromptVariables =
    AiCommonPromptVariables(
        variables = decodeAiPromptVariables(this[AiCommonPromptVariablesRows.variables]),
        updatedAt = this[AiCommonPromptVariablesRows.updatedAt].toKotlinInstant(),
    )

fun UpdateBuilder<*>.fromDomain(commonVariables: AiCommonPromptVariables) {
    this[AiCommonPromptVariablesRows.variables] = encodeAiPromptVariables(commonVariables.variables)
    this[AiCommonPromptVariablesRows.updatedAt] = commonVariables.updatedAt.toJavaInstant()
}
