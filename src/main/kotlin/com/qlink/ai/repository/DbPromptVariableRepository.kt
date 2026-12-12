package com.qlink.ai.repository

import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.dto.CommonPromptVariablesQuery
import com.qlink.ai.dto.toPromptVariableQueryOrNull
import com.qlink.ai.repository.table.PromptVariables
import com.qlink.ai.repository.table.PromptVariablesHistory
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.fromSavedPromptVariable
import com.qlink.ai.repository.table.toPromptVariableDomain
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.ResultRow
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
    override suspend fun findByProviderId(providerId: Long): List<PromptVariable> =
        PromptVariables
            .selectAll()
            .where { PromptVariables.providerId eq providerId }
            .map { it.toPromptVariableDomain() }
            .sortedBy { it.name }

    override suspend fun findCommonVariables(): List<PromptVariable> =
        PromptVariables
            .selectAll()
            .where { PromptVariables.providerId.isNull() }
            .map { it.toPromptVariableDomain() }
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
            variables = rows.mapNotNull { it.toPromptVariableQueryOrNull() }.sortedBy { it.name },
            updatedAt = updatedAt?.toKotlinInstant(),
        )
    }

    override suspend fun replaceProviderVariables(
        providerId: Long,
        variables: List<PromptVariable>,
        adminId: Long,
    ) {
        PromptVariables.deleteWhere { PromptVariables.providerId eq providerId }
        val saved = PromptVariables.batchInsert(variables) { fromDomain(it) }
        writeHistory(rows = saved, adminId = adminId)
    }

    override suspend fun replaceCommonVariables(
        variables: List<PromptVariable>,
        updatedAt: Instant,
        adminId: Long,
    ) {
        val names = variables.map { it.name }
        val deleted =
            PromptVariables
                .deleteReturning { PromptVariables.providerId.isNull() and (PromptVariables.name notInList names) }
                .toList()
        writeHistory(rows = deleted, adminId = adminId, updatedAt = updatedAt)
        val existingIds =
            PromptVariables
                .select(PromptVariables.id, PromptVariables.name)
                .where { PromptVariables.providerId.isNull() }
                .associate { it[PromptVariables.name] to it[PromptVariables.id] }
        val saved =
            variables.map { variable ->
                val id = existingIds[variable.name]
                if (id == null) {
                    PromptVariables.insertReturning { it.fromDomain(variable) }.single()
                } else {
                    PromptVariables.updateReturning(where = { PromptVariables.id eq id }) { it.fromDomain(variable) }.single()
                }
            }
        writeHistory(rows = saved, adminId = adminId)
    }

    private fun writeHistory(
        rows: List<ResultRow>,
        adminId: Long,
        updatedAt: Instant? = null,
    ) {
        PromptVariablesHistory.batchInsert(rows, shouldReturnGeneratedValues = false) {
            fromSavedPromptVariable(row = it, adminId = adminId, updatedAt = updatedAt)
        }
    }
}
