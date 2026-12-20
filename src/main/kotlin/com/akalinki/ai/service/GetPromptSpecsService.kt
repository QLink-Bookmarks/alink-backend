package com.akalinki.ai.service

import com.akalinki.ai.dto.PromptSpecsResponse
import com.akalinki.ai.dto.toResponse
import com.akalinki.ai.repository.PromptSpecRepository
import com.akalinki.common.transaction.TransactionRunner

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
