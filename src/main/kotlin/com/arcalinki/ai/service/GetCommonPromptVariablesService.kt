package com.arcalinki.ai.service

import com.arcalinki.ai.dto.CommonPromptVariablesResponse
import com.arcalinki.ai.dto.toResponse
import com.arcalinki.ai.repository.PromptVariableRepository
import com.arcalinki.common.transaction.TransactionRunner

class GetCommonPromptVariablesService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val promptVariableRepository: PromptVariableRepository,
) {
    suspend fun getCommonPromptVariables(loginId: Long): CommonPromptVariablesResponse =
        tx.readOnly {
            adminValidator.validate(loginId)
            val common = promptVariableRepository.findCommonQuery()
            CommonPromptVariablesResponse(
                variables =
                    common.variables
                        .map { it.toResponse() },
                updatedAt = common.updatedAt,
            )
        }
}
