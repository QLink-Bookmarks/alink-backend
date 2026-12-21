package com.arcalinki.ai.repository

import com.arcalinki.ai.domain.AiJobFailure
import com.arcalinki.ai.repository.table.AiJobFailures
import com.arcalinki.ai.repository.table.fromDomain
import com.arcalinki.ai.repository.table.toAiJobFailureDomain
import org.jetbrains.exposed.v1.jdbc.insertReturning

class DbAiJobFailureRepository : AiJobFailureRepository {
    override suspend fun insert(failure: AiJobFailure): AiJobFailure =
        AiJobFailures
            .insertReturning { it.fromDomain(failure) }
            .single()
            .toAiJobFailureDomain()
}
