package com.qlink.ai.repository

import com.qlink.ai.domain.AiJobFailure

interface AiJobFailureRepository {
    suspend fun insert(failure: AiJobFailure): AiJobFailure
}
