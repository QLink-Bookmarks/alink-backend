package com.arcalinki.ai.repository

import com.arcalinki.ai.domain.PromptVariable
import com.arcalinki.ai.dto.CommonPromptVariablesQuery
import com.arcalinki.ai.dto.toPromptVariableQueryOrNull
import com.arcalinki.ai.repository.table.PromptVariables
import com.arcalinki.ai.repository.table.PromptVariablesHistory
import com.arcalinki.ai.repository.table.fromDomain
import com.arcalinki.ai.repository.table.fromSavedPromptVariable
import com.arcalinki.ai.repository.table.selectLatestVariables
import com.arcalinki.ai.repository.table.toPromptVariableDomain
import org.jetbrains.exposed.v1.core.alias
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteReturning
import org.jetbrains.exposed.v1.jdbc.insert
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
            .where {
                PromptVariables.providerId
                    .isNull()
            }.map { it.toPromptVariableDomain() }
            .sortedBy { it.name }

    override suspend fun findCommonQuery(): CommonPromptVariablesQuery {
        val variables =
            PromptVariables
                .selectLatestVariables()
                .where {
                    PromptVariables.providerId
                        .isNull()
                }.alias("common_variables")
        val rows =
            variables
                .select(
                    variables[PromptVariables.name],
                    variables[PromptVariables.value],
                    variables[PromptVariables.updatedAt],
                ).toList()
        return CommonPromptVariablesQuery(
            variables =
                rows
                    .mapNotNull { it.toPromptVariableQueryOrNull(variables) }
                    .sortedBy { it.name },
            updatedAt =
                rows
                    .maxOfOrNull { it[variables[PromptVariables.updatedAt]] }
                    ?.toKotlinInstant(),
        )
    }

    override suspend fun insert(
        variable: PromptVariable,
        adminId: Long,
    ) {
        val saved =
            PromptVariables
                .insertReturning { it.fromDomain(variable) }
                .single()
        PromptVariablesHistory.insert { it.fromSavedPromptVariable(row = saved, adminId = adminId) }
    }

    override suspend fun update(
        variable: PromptVariable,
        adminId: Long,
    ) {
        val saved =
            PromptVariables
                .updateReturning(where = {
                    PromptVariables.id eq variable.id!!
                }) { it.fromDomain(variable) }
                .single()
        PromptVariablesHistory.insert { it.fromSavedPromptVariable(row = saved, adminId = adminId) }
    }

    override suspend fun delete(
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
        PromptVariablesHistory.batchInsert(deleted, shouldReturnGeneratedValues = false) {
            fromSavedPromptVariable(row = it, adminId = adminId, updatedAt = updatedAt)
        }
    }
}
