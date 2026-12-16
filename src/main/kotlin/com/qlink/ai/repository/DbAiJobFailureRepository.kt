package com.qlink.ai.repository

import com.qlink.ai.domain.AiJobFailure
import com.qlink.ai.repository.table.AiJobFailures
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.toAiJobFailureDomain
import org.jetbrains.exposed.v1.jdbc.insertReturning

class DbAiJobFailureRepository : AiJobFailureRepository {
    override suspend fun insert(failure: AiJobFailure): AiJobFailure =
        AiJobFailures
            .insertReturning { it.fromDomain(failure) }
            .single()
            .toAiJobFailureDomain()
}
