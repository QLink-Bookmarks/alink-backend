package com.qlink.ai.service

import com.qlink.ai.dto.AiCommonPromptVariablesResponse
import com.qlink.ai.dto.toResponse
import com.qlink.ai.repository.AiCommonPromptVariablesRepository
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.transaction.TransactionRunner

class GetAiCommonPromptVariablesService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val aiCommonPromptVariablesRepository: AiCommonPromptVariablesRepository,
) {
    suspend fun getCommonPromptVariables(loginId: Long): AiCommonPromptVariablesResponse =
        tx.readOnly {
            adminValidator.validate(loginId)
            val common = aiCommonPromptVariablesRepository.findQuery() ?: throw BusinessException(ErrorCode.COMMON_INTERNAL_SERVER_ERROR)
            AiCommonPromptVariablesResponse(variables = common.variables.map { it.toResponse() }, updatedAt = common.updatedAt)
        }
}
