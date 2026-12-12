package com.qlink.ai.service

import com.qlink.ai.domain.CommonPromptVariables
import com.qlink.ai.domain.service.CommonPromptVariablesDomainService
import com.qlink.ai.dto.CommonPromptVariablesResponse
import com.qlink.ai.dto.UpdateCommonPromptVariablesRequest
import com.qlink.ai.dto.toDomainInput
import com.qlink.ai.dto.toResponse
import com.qlink.ai.repository.PromptSpecRepository
import com.qlink.ai.repository.PromptVariableRepository
import com.qlink.common.transaction.TransactionRunner
import kotlin.time.Clock

class UpdateCommonPromptVariablesService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val promptSpecRepository: PromptSpecRepository,
    private val promptVariableRepository: PromptVariableRepository,
) {
    suspend fun updateCommonPromptVariables(
        loginId: Long,
        request: UpdateCommonPromptVariablesRequest,
    ): CommonPromptVariablesResponse =
        tx.required {
            adminValidator.validate(loginId)
            promptSpecRepository.lockForSave()
            val current = promptVariableRepository.findCommonQuery()
            val now = Clock.System.now()
            val updated =
                CommonPromptVariablesDomainService.update(
                    commonVariables = CommonPromptVariables(variables = current.variables, updatedAt = current.updatedAt),
                    promptContents = promptSpecRepository.findCurrentContents(),
                    variables = request.variables.map { it.toDomainInput() },
                    now = now,
                )
            promptVariableRepository.replace(providerId = null, variables = updated.variables, updatedAt = now, adminId = loginId)
            val saved = promptVariableRepository.findCommonQuery()
            CommonPromptVariablesResponse(variables = saved.variables.map { it.toResponse() }, updatedAt = saved.updatedAt)
        }
}
