package com.arcalinki.ai.service

import com.arcalinki.ai.dto.PromptSpecsResponse
import com.arcalinki.ai.dto.toResponse
import com.arcalinki.ai.repository.PromptSpecRepository
import com.arcalinki.common.transaction.TransactionRunner

class GetPromptSpecsService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val promptSpecRepository: PromptSpecRepository,
) {
    suspend fun getPromptSpecs(loginId: Long): PromptSpecsResponse =
        tx.readOnly {
            adminValidator.validate(loginId)
            PromptSpecsResponse(
                promptSpecs =
                    promptSpecRepository
                        .findRegisteredQueries()
                        .map { it.toResponse() },
            )
        }
}
