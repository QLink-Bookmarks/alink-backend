package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiPromptSpecChange
import com.qlink.ai.domain.AiPromptVariable
import com.qlink.user.repository.table.Users
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object AiPromptSpecChanges : Table("ai_prompt_spec_changes") {
    val id = long("id").autoIncrement()
    val promptSpecId = reference("prompt_spec_id", AiPromptSpecs.id, onDelete = ReferenceOption.CASCADE)
    val adminId = reference("admin_id", Users.id, onDelete = ReferenceOption.SET_NULL).nullable()
    val changedAt = timestamp("changed_at")
    val systemPrompt = text("system_prompt")
    val userPromptTemplate = text("user_prompt_template")
    val outputSchema = text("output_schema")

    override val primaryKey = PrimaryKey(id)

    init {
        index("ai_prompt_spec_changes_prompt_spec_id_idx", false, promptSpecId)
        index("ai_prompt_spec_changes_admin_id_idx", false, adminId)
    }
}

fun ResultRow.toAiPromptSpecChangeDomain(variables: List<AiPromptVariable>): AiPromptSpecChange =
    AiPromptSpecChange(
        id = this[AiPromptSpecChanges.id],
        promptSpecId = this[AiPromptSpecChanges.promptSpecId],
        adminId = this[AiPromptSpecChanges.adminId],
        changedAt = this[AiPromptSpecChanges.changedAt].toKotlinInstant(),
        systemPrompt = this[AiPromptSpecChanges.systemPrompt],
        userPromptTemplate = this[AiPromptSpecChanges.userPromptTemplate],
        outputSchema = this[AiPromptSpecChanges.outputSchema],
        variables = variables,
    )

fun UpdateBuilder<*>.fromDomain(change: AiPromptSpecChange) {
    this[AiPromptSpecChanges.promptSpecId] = change.promptSpecId
    this[AiPromptSpecChanges.adminId] = change.adminId
    this[AiPromptSpecChanges.changedAt] = change.changedAt.toJavaInstant()
    this[AiPromptSpecChanges.systemPrompt] = change.systemPrompt
    this[AiPromptSpecChanges.userPromptTemplate] = change.userPromptTemplate
    this[AiPromptSpecChanges.outputSchema] = change.outputSchema
}
