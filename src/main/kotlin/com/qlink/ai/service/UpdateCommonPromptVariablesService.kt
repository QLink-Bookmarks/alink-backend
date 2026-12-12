package com.qlink.ai.service

import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.domain.service.PromptSpecDomainService
import com.qlink.ai.dto.CommonPromptVariablesResponse
import com.qlink.ai.dto.UpdateCommonPromptVariablesRequest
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
            val current = promptVariableRepository.findCommonVariables()
            val prompts = promptSpecRepository.findCurrent()
            val now = Clock.System.now()
            val variables =
                request.variables.map {
                    PromptVariable.create(providerId = null, name = it.name, value = it.value, now = now)
                }
            PromptSpecDomainService.validateVariables(variables)
            PromptSpecDomainService.validateCommonVariables(currentVariables = current, variables = variables, prompts = prompts)
            promptVariableRepository.deleteByNames(
                providerId = null,
                names = PromptVariable.removedNames(current = current, requested = variables),
                updatedAt = now,
                adminId = loginId,
            )
            promptVariableRepository.save(
                variables = PromptVariable.rowsToSave(current = current, requested = variables),
                adminId = loginId,
            )
            val saved = promptVariableRepository.findCommonQuery()
            CommonPromptVariablesResponse(variables = saved.variables.map { it.toResponse() }, updatedAt = saved.updatedAt)
        }
}
