package com.qlink.ai.repository

import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.domain.PromptVariableHistory
import com.qlink.ai.dto.CommonPromptVariablesQuery
import com.qlink.ai.repository.table.PromptVariables
import com.qlink.ai.repository.table.PromptVariablesHistory
import com.qlink.ai.repository.table.fromPromptVariable
import com.qlink.ai.repository.table.fromSavedPromptVariable
import com.qlink.ai.repository.table.toPromptVariableHistory
import com.qlink.ai.repository.table.toPromptVariableOrNull
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.alias
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.core.notInList
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteReturning
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.updateReturning
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

class DbPromptVariableRepository : PromptVariableRepository {
    override suspend fun findCommonVariables(): List<PromptVariable> =
        PromptVariables
            .select(PromptVariables.name, PromptVariables.value)
            .where { PromptVariables.providerId.isNull() }
            .mapNotNull { it.toPromptVariableOrNull() }
            .sortedBy { it.name }

    override suspend fun findCommonQuery(): CommonPromptVariablesQuery {
        val latestHistoryTime = PromptVariablesHistory.updatedAt.max().alias("last_saved_at")
        val history =
            PromptVariablesHistory
                .select(latestHistoryTime)
                .where { PromptVariablesHistory.providerId.isNull() }
                .alias("common_history")
        val rows =
            history
                .join(PromptVariables, JoinType.LEFT, additionalConstraint = { PromptVariables.providerId.isNull() })
                .select(PromptVariables.name, PromptVariables.value, PromptVariables.updatedAt, history[latestHistoryTime])
                .toList()
        val latestRowTime = rows.mapNotNull { it.getOrNull(PromptVariables.updatedAt) }.maxOrNull()
        val updatedAt = listOfNotNull(latestRowTime, rows.first().getOrNull(history[latestHistoryTime])).maxOrNull()
        return CommonPromptVariablesQuery(
            variables = rows.mapNotNull { it.toPromptVariableOrNull() }.sortedBy { it.name },
            updatedAt = updatedAt?.toKotlinInstant(),
        )
    }

    override suspend fun replace(
        providerId: Long?,
        variables: List<PromptVariable>,
        updatedAt: Instant,
        adminId: Long,
    ) {
        val saved =
            if (providerId == null) {
                replaceCommon(variables = variables, updatedAt = updatedAt, adminId = adminId)
            } else {
                PromptVariables.deleteWhere { PromptVariables.providerId eq providerId }
                PromptVariables.batchInsert(variables) {
                    fromPromptVariable(providerId = providerId, value = it, updatedAt = updatedAt)
                }
            }
        PromptVariablesHistory.batchInsert(saved, shouldReturnGeneratedValues = false) {
            fromSavedPromptVariable(row = it, adminId = adminId)
        }
    }

    private fun replaceCommon(
        variables: List<PromptVariable>,
        updatedAt: Instant,
        adminId: Long,
    ): List<ResultRow> {
        val names = variables.map { it.name }
        val deleted =
            PromptVariables
                .deleteReturning { PromptVariables.providerId.isNull() and (PromptVariables.name notInList names) }
                .toList()
        PromptVariablesHistory.batchInsert(deleted, shouldReturnGeneratedValues = false) {
            fromSavedPromptVariable(row = it, adminId = adminId, updatedAt = updatedAt)
        }
        val existingIds =
            PromptVariables
                .select(PromptVariables.id, PromptVariables.name)
                .where { PromptVariables.providerId.isNull() }
                .associate { it[PromptVariables.name] to it[PromptVariables.id] }
        return variables.map { variable ->
            val id = existingIds[variable.name]
            if (id == null) {
                PromptVariables
                    .insertReturning {
                        it.fromPromptVariable(providerId = null, value = variable, updatedAt = updatedAt)
                    }.single()
            } else {
                PromptVariables
                    .updateReturning(where = { PromptVariables.id eq id }) {
                        it.fromPromptVariable(providerId = null, value = variable, updatedAt = updatedAt)
                    }.single()
            }
        }
    }

    override suspend fun findHistory(providerId: Long?): List<PromptVariableHistory> =
        PromptVariablesHistory
            .selectAll()
            .where { PromptVariablesHistory.providerId eq providerId }
            .orderBy(PromptVariablesHistory.historyId to SortOrder.ASC)
            .map { it.toPromptVariableHistory() }
}
