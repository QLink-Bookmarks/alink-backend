package com.arcalinki.ai.repository

import com.arcalinki.ai.domain.AiJobFailure

interface AiJobFailureRepository {
    suspend fun insert(failure: AiJobFailure): AiJobFailure
}
