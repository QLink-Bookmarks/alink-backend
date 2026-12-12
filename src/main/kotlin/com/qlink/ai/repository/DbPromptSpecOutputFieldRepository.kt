package com.qlink.ai.repository

import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.repository.table.PromptSpecOutputFields
import com.qlink.ai.repository.table.PromptSpecOutputFieldsHistory
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.fromSavedPromptSpecOutputField
import com.qlink.ai.repository.table.selectLatestOutputFields
import com.qlink.ai.repository.table.toPromptSpecOutputFieldDomain
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.updateReturning

class DbPromptSpecOutputFieldRepository : PromptSpecOutputFieldRepository {
    override suspend fun findByProviderId(providerId: Long): List<PromptSpecOutputField> =
        PromptSpecOutputFields
            .selectLatestOutputFields()
            .where { PromptSpecOutputFields.providerId eq providerId }
            .map { it.toPromptSpecOutputFieldDomain() }
            .sortedBy { it.field }

    override suspend fun save(
        fields: List<PromptSpecOutputField>,
        adminId: Long,
    ) {
        val saved =
            fields.map { field ->
                val id = field.id
                if (id == null) {
                    PromptSpecOutputFields.insertReturning { it.fromDomain(field) }.single()
                } else {
                    PromptSpecOutputFields.updateReturning(where = { PromptSpecOutputFields.id eq id }) { it.fromDomain(field) }.single()
                }
            }
        PromptSpecOutputFieldsHistory.batchInsert(saved, shouldReturnGeneratedValues = false) {
            fromSavedPromptSpecOutputField(row = it, adminId = adminId)
        }
    }
}
