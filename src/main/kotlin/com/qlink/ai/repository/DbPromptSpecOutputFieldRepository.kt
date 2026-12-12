package com.qlink.ai.repository

import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.PromptSpecOutputFieldHistory
import com.qlink.ai.repository.table.PromptSpecOutputFields
import com.qlink.ai.repository.table.PromptSpecOutputFieldsHistory
import com.qlink.ai.repository.table.fromPromptSpecOutputField
import com.qlink.ai.repository.table.fromSavedPromptSpecOutputField
import com.qlink.ai.repository.table.toPromptSpecOutputFieldHistory
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.selectAll
import kotlin.time.Instant

class DbPromptSpecOutputFieldRepository : PromptSpecOutputFieldRepository {
    override suspend fun replace(
        providerId: Long,
        fields: List<PromptSpecOutputField>,
        updatedAt: Instant,
        adminId: Long,
    ) {
        PromptSpecOutputFields.deleteWhere { PromptSpecOutputFields.providerId eq providerId }
        val saved =
            PromptSpecOutputFields.batchInsert(fields) {
                fromPromptSpecOutputField(providerId = providerId, value = it, updatedAt = updatedAt)
            }
        PromptSpecOutputFieldsHistory.batchInsert(saved, shouldReturnGeneratedValues = false) {
            fromSavedPromptSpecOutputField(row = it, adminId = adminId)
        }
    }

    override suspend fun findHistory(providerId: Long): List<PromptSpecOutputFieldHistory> =
        PromptSpecOutputFieldsHistory
            .selectAll()
            .where { PromptSpecOutputFieldsHistory.providerId eq providerId }
            .orderBy(PromptSpecOutputFieldsHistory.historyId to SortOrder.ASC)
            .map { it.toPromptSpecOutputFieldHistory() }
}
