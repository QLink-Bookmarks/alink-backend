package com.akalinki.ai.repository

import com.akalinki.ai.domain.AiJobFailure

interface AiJobFailureRepository {
    suspend fun insert(failure: AiJobFailure): AiJobFailure
}
