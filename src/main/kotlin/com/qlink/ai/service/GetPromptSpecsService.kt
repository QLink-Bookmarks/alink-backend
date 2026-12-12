package com.qlink.ai.service

import com.qlink.ai.dto.PromptSpecsResponse
import com.qlink.ai.dto.toPromptSpecResponse
import com.qlink.ai.dto.toResponse
import com.qlink.ai.repository.PromptSpecRepository
import com.qlink.common.transaction.TransactionRunner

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
                    promptSpecRepository.findRegisteredQueries().map {
                        toPromptSpecResponse(
                            providerId = it.providerId,
                            type = it.type,
                            systemPrompt = it.systemPrompt.orEmpty(),
                            userPromptTemplate = it.userPromptTemplate.orEmpty(),
                            variables = it.variables.map { variable -> variable.toResponse() },
                            outputDescriptions = it.outputDescriptions,
                            updatedAt = it.updatedAt,
                        )
                    },
            )
        }
}
