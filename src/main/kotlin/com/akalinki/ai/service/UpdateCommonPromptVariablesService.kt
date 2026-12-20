package com.akalinki.ai.service

import com.akalinki.ai.domain.PromptVariable
import com.akalinki.ai.domain.service.PromptSpecDomainService
import com.akalinki.ai.dto.CommonPromptVariablesResponse
import com.akalinki.ai.dto.UpdateCommonPromptVariablesRequest
import com.akalinki.ai.dto.toResponse
import com.akalinki.ai.repository.PromptSpecRepository
import com.akalinki.ai.repository.PromptVariableRepository
import com.akalinki.common.transaction.TransactionRunner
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
