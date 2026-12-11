package com.qlink.ai.repository.table

import com.qlink.ai.domain.AiCommonPromptVariableChange
import com.qlink.ai.domain.AiPromptVariable
import com.qlink.user.repository.table.Users
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object AiCommonPromptVariableChanges : Table("ai_common_prompt_variable_changes") {
    val id = long("id").autoIncrement()
    val adminId = reference("admin_id", Users.id, onDelete = ReferenceOption.SET_NULL).nullable()
    val changedAt = timestamp("changed_at")

    override val primaryKey = PrimaryKey(id)

    init {
        index("ai_common_prompt_variable_changes_admin_id_idx", false, adminId)
    }
}

fun ResultRow.toAiCommonPromptVariableChangeDomain(variables: List<AiPromptVariable>): AiCommonPromptVariableChange =
    AiCommonPromptVariableChange(
        id = this[AiCommonPromptVariableChanges.id],
        adminId = this[AiCommonPromptVariableChanges.adminId],
        changedAt = this[AiCommonPromptVariableChanges.changedAt].toKotlinInstant(),
        variables = variables,
    )

fun UpdateBuilder<*>.fromDomain(change: AiCommonPromptVariableChange) {
    this[AiCommonPromptVariableChanges.adminId] = change.adminId
    this[AiCommonPromptVariableChanges.changedAt] = change.changedAt.toJavaInstant()
}
