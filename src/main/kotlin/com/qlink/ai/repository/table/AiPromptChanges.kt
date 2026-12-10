package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiPromptChange
import com.qlink.ai.domain.AiProviderType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object AiPromptChanges : Table("ai_prompt_changes") {
    val id = long("id").autoIncrement()
    val adminId = long("admin_id")
    val changedAt = timestamp("changed_at")
    val promptSpecId = long("prompt_spec_id").nullable()
    val type = enumerationByName<AiProviderType>("type", 10).nullable()
    val systemPrompt = text("system_prompt").nullable()
    val userPromptTemplate = text("user_prompt_template").nullable()
    val variables = text("variables")
    val outputSchema = text("output_schema").nullable()

    override val primaryKey = PrimaryKey(id)
}

fun ResultRow.toAiPromptChangeDomain(): AiPromptChange =
    AiPromptChange(
        id = this[AiPromptChanges.id],
        adminId = this[AiPromptChanges.adminId],
        changedAt = this[AiPromptChanges.changedAt].toKotlinInstant(),
        promptSpecId = this[AiPromptChanges.promptSpecId],
        type = this[AiPromptChanges.type],
        systemPrompt = this[AiPromptChanges.systemPrompt],
        userPromptTemplate = this[AiPromptChanges.userPromptTemplate],
        variables = decodeAiPromptVariables(this[AiPromptChanges.variables]),
        outputSchema = this[AiPromptChanges.outputSchema],
    )

fun UpdateBuilder<*>.fromDomain(change: AiPromptChange) {
    this[AiPromptChanges.adminId] = change.adminId
    this[AiPromptChanges.changedAt] = change.changedAt.toJavaInstant()
    this[AiPromptChanges.promptSpecId] = change.promptSpecId
    this[AiPromptChanges.type] = change.type
    this[AiPromptChanges.systemPrompt] = change.systemPrompt
    this[AiPromptChanges.userPromptTemplate] = change.userPromptTemplate
    this[AiPromptChanges.variables] = encodeAiPromptVariables(change.variables)
    this[AiPromptChanges.outputSchema] = change.outputSchema
}
