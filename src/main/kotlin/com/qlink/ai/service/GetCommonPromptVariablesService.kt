package com.qlink.ai.service

import com.qlink.ai.dto.CommonPromptVariablesResponse
import com.qlink.ai.dto.toResponse
import com.qlink.ai.repository.PromptVariableRepository
import com.qlink.common.transaction.TransactionRunner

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
