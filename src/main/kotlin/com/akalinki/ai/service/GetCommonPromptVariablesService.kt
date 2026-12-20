package com.akalinki.ai.service

import com.akalinki.ai.dto.CommonPromptVariablesResponse
import com.akalinki.ai.dto.toResponse
import com.akalinki.ai.repository.PromptVariableRepository
import com.akalinki.common.transaction.TransactionRunner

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
