package com.qlink.ai.repository

import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.dto.CommonPromptVariablesQuery
import com.qlink.ai.dto.toPromptVariableQueryOrNull
import com.qlink.ai.repository.table.PromptVariables
import com.qlink.ai.repository.table.PromptVariablesHistory
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.fromSavedPromptVariable
import com.qlink.ai.repository.table.selectLatestVariables
import com.qlink.ai.repository.table.toPromptVariableDomain
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.alias
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteReturning
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.updateReturning
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

class DbPromptVariableRepository : PromptVariableRepository {
    override suspend fun findByProviderId(providerId: Long): List<PromptVariable> =
        PromptVariables
            .selectLatestVariables()
            .where { PromptVariables.providerId eq providerId }
            .map { it.toPromptVariableDomain() }
            .sortedBy { it.name }

    override suspend fun findCommonVariables(): List<PromptVariable> =
        PromptVariables
            .selectLatestVariables()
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
        val variables = PromptVariables.selectLatestVariables().where { PromptVariables.providerId.isNull() }.alias("common_variables")
        val rows =
            history
                .join(variables, JoinType.LEFT, additionalConstraint = { variables[PromptVariables.providerId].isNull() })
                .select(
                    variables[PromptVariables.name],
                    variables[PromptVariables.value],
                    variables[PromptVariables.updatedAt],
                    history[latestHistoryTime],
                ).toList()
        val latestRowTime = rows.mapNotNull { it.getOrNull(variables[PromptVariables.updatedAt]) }.maxOrNull()
        val updatedAt = listOfNotNull(latestRowTime, rows.first().getOrNull(history[latestHistoryTime])).maxOrNull()
        return CommonPromptVariablesQuery(
            variables = rows.mapNotNull { it.toPromptVariableQueryOrNull(variables) }.sortedBy { it.name },
            updatedAt = updatedAt?.toKotlinInstant(),
        )
    }

    override suspend fun save(
        variables: List<PromptVariable>,
        adminId: Long,
    ) {
        val saved =
            variables.map { variable ->
                val id = variable.id
                if (id == null) {
                    PromptVariables.insertReturning { it.fromDomain(variable) }.single()
                } else {
                    PromptVariables.updateReturning(where = { PromptVariables.id eq id }) { it.fromDomain(variable) }.single()
                }
            }
        writeHistory(rows = saved, adminId = adminId)
    }

    override suspend fun deleteByNames(
        providerId: Long?,
        names: Set<String>,
        updatedAt: Instant,
        adminId: Long,
    ) {
        if (names.isEmpty()) return
        val deleted =
            PromptVariables
                .deleteReturning { (PromptVariables.providerId eq providerId) and (PromptVariables.name inList names) }
                .toList()
        writeHistory(rows = deleted, adminId = adminId, updatedAt = updatedAt)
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
