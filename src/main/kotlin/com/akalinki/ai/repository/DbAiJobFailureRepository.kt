package com.akalinki.ai.repository

import com.akalinki.ai.domain.AiJobFailure
import com.akalinki.ai.repository.table.AiJobFailures
import com.akalinki.ai.repository.table.fromDomain
import com.akalinki.ai.repository.table.toAiJobFailureDomain
import org.jetbrains.exposed.v1.jdbc.insertReturning

class DbAiJobFailureRepository : AiJobFailureRepository {
    override suspend fun insert(failure: AiJobFailure): AiJobFailure =
        AiJobFailures
            .insertReturning { it.fromDomain(failure) }
            .single()
            .toAiJobFailureDomain()
}
