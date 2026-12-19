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
            val current =
                promptVariableRepository
                    .findCommonVariables()
                    .associateBy { it.name }
            val prompts = promptSpecRepository.findCurrent()
            val now =
                Clock.System
                    .now()
            val variables =
                request.variables.map {
                    current[it.name]?.changeValue(value = it.value, now = now)
                        ?: PromptVariable.create(providerId = null, name = it.name, value = it.value, now = now)
                }
            PromptSpecDomainService.validateVariables(variables)
            val removedNames =
                current.keys -
                    variables
                        .map { it.name }
                        .toSet()
            PromptSpecDomainService.validateCommonVariableRemoval(removedNames = removedNames, prompts = prompts)
            promptVariableRepository.delete(providerId = null, names = removedNames, updatedAt = now, adminId = loginId)
            variables.forEach { variable ->
                when (current[variable.name]) {
                    null -> promptVariableRepository.insert(variable = variable, adminId = loginId)
                    variable -> Unit
                    else -> promptVariableRepository.update(variable = variable, adminId = loginId)
                }
            }
            val saved = promptVariableRepository.findCommonQuery()
            CommonPromptVariablesResponse(
                variables =
                    saved.variables
                        .map { it.toResponse() },
                updatedAt = saved.updatedAt,
            )
        }
}
