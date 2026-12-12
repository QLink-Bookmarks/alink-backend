package com.qlink.ai.repository

import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.repository.table.PromptSpecOutputFields
import com.qlink.ai.repository.table.PromptSpecOutputFieldsHistory
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.fromSavedPromptSpecOutputField
import com.qlink.ai.repository.table.toPromptSpecOutputFieldDomain
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.selectAll

class DbPromptSpecOutputFieldRepository : PromptSpecOutputFieldRepository {
    override suspend fun findByProviderId(providerId: Long): List<PromptSpecOutputField> =
        PromptSpecOutputFields
            .selectAll()
            .where { PromptSpecOutputFields.providerId eq providerId }
            .map { it.toPromptSpecOutputFieldDomain() }
            .sortedBy { it.field }

    override suspend fun replace(
        providerId: Long,
        fields: List<PromptSpecOutputField>,
        adminId: Long,
    ) {
        PromptSpecOutputFields.deleteWhere { PromptSpecOutputFields.providerId eq providerId }
        val saved =
            PromptSpecOutputFields.batchInsert(fields) {
                fromDomain(it)
            }
        PromptSpecOutputFieldsHistory.batchInsert(saved, shouldReturnGeneratedValues = false) {
            fromSavedPromptSpecOutputField(row = it, adminId = adminId)
        }
    }
}
