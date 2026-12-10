package com.qlink.ai.repository

import com.qlink.ai.domain.AiPromptChange
import com.qlink.ai.repository.table.AiPromptChanges
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.toAiPromptChangeDomain
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll

class DbAiPromptChangeRepository : AiPromptChangeRepository {
    override suspend fun insert(change: AiPromptChange) {
        AiPromptChanges.insert { it.fromDomain(change) }
    }

    override suspend fun findAll(): List<AiPromptChange> =
        AiPromptChanges.selectAll().orderBy(AiPromptChanges.id to SortOrder.ASC).map { it.toAiPromptChangeDomain() }
}
