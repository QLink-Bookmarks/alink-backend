package com.qlink.ai.service

import com.qlink.ai.dto.AiPromptSpecsResponse
import com.qlink.ai.dto.toAiPromptSpecResponse
import com.qlink.ai.repository.AiPromptSpecRepository
import com.qlink.common.transaction.TransactionRunner

class GetAiPromptSpecsService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val aiPromptSpecRepository: AiPromptSpecRepository,
) {
    suspend fun getPromptSpecs(loginId: Long): AiPromptSpecsResponse =
        tx.readOnly {
            adminValidator.validate(loginId)
            AiPromptSpecsResponse(
                promptSpecs =
                    aiPromptSpecRepository.findRegisteredQueries().map {
                        toAiPromptSpecResponse(
                            id = it.id,
                            type = it.type,
                            systemPrompt = it.systemPrompt,
                            userPromptTemplate = it.userPromptTemplate,
                            variables = it.variables,
                            outputSchema = it.outputSchema,
                            updatedAt = it.updatedAt,
                        )
                    },
            )
        }
}
