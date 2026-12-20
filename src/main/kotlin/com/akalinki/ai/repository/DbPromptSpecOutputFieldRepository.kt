package com.akalinki.ai.repository

import com.akalinki.ai.domain.PromptSpecOutputField
import com.akalinki.ai.repository.table.PromptSpecOutputFields
import com.akalinki.ai.repository.table.PromptSpecOutputFieldsHistory
import com.akalinki.ai.repository.table.fromDomain
import com.akalinki.ai.repository.table.fromSavedPromptSpecOutputField
import com.akalinki.ai.repository.table.selectLatestOutputFields
import com.akalinki.ai.repository.table.toPromptSpecOutputFieldDomain
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.updateReturning

class DbPromptSpecOutputFieldRepository : PromptSpecOutputFieldRepository {
    override suspend fun findByProviderId(providerId: Long): List<PromptSpecOutputField> =
        PromptSpecOutputFields
            .selectLatestOutputFields()
            .where { PromptSpecOutputFields.providerId eq providerId }
            .map { it.toPromptSpecOutputFieldDomain() }
            .sortedBy { it.field }

    override suspend fun insert(
        field: PromptSpecOutputField,
        adminId: Long,
    ) {
        val saved =
            PromptSpecOutputFields
                .insertReturning { it.fromDomain(field) }
                .single()
        PromptSpecOutputFieldsHistory.insert { it.fromSavedPromptSpecOutputField(row = saved, adminId = adminId) }
    }

    override suspend fun update(
        field: PromptSpecOutputField,
        adminId: Long,
    ) {
        val saved =
            PromptSpecOutputFields
                .updateReturning(where = {
                    PromptSpecOutputFields.id eq field.id!!
                }) { it.fromDomain(field) }
                .single()
        PromptSpecOutputFieldsHistory.insert { it.fromSavedPromptSpecOutputField(row = saved, adminId = adminId) }
    }
}
