package com.qlink.ai.service

import com.qlink.ai.domain.AiPromptChange
import com.qlink.ai.domain.service.AiCommonPromptVariablesDomainService
import com.qlink.ai.dto.AiCommonPromptVariablesResponse
import com.qlink.ai.dto.UpdateAiCommonPromptVariablesRequest
import com.qlink.ai.dto.toDomainInput
import com.qlink.ai.dto.toResponse
import com.qlink.ai.repository.AiCommonPromptVariablesRepository
import com.qlink.ai.repository.AiPromptChangeRepository
import com.qlink.ai.repository.AiPromptSpecRepository
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.transaction.TransactionRunner
import kotlin.time.Clock

class UpdateAiCommonPromptVariablesService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val aiCommonPromptVariablesRepository: AiCommonPromptVariablesRepository,
    private val aiPromptSpecRepository: AiPromptSpecRepository,
    private val aiPromptChangeRepository: AiPromptChangeRepository,
) {
    suspend fun updateCommonPromptVariables(
        loginId: Long,
        request: UpdateAiCommonPromptVariablesRequest,
    ): AiCommonPromptVariablesResponse =
        tx.required {
            adminValidator.validate(loginId)
            val common = aiCommonPromptVariablesRepository.find() ?: throw BusinessException(ErrorCode.COMMON_INTERNAL_SERVER_ERROR)
            val saved =
                aiCommonPromptVariablesRepository.update(
                    AiCommonPromptVariablesDomainService.update(
                        commonVariables = common,
                        promptSpecs = aiPromptSpecRepository.findAll(),
                        variables = request.variables.map { it.toDomainInput() },
                        now = Clock.System.now(),
                    ),
                )
            aiPromptChangeRepository.insert(
                AiPromptChange(adminId = loginId, changedAt = saved.updatedAt, variables = saved.variables),
            )
            AiCommonPromptVariablesResponse(variables = saved.variables.map { it.toResponse() }, updatedAt = saved.updatedAt)
        }
}
