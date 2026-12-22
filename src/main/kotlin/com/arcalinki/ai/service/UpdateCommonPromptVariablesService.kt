package com.arcalinki.ai.service

import com.arcalinki.ai.domain.PromptVariable
import com.arcalinki.ai.domain.service.PromptSpecDomainService
import com.arcalinki.ai.dto.CommonPromptVariablesResponse
import com.arcalinki.ai.dto.UpdateCommonPromptVariablesRequest
import com.arcalinki.ai.dto.toResponse
import com.arcalinki.ai.repository.PromptSpecRepository
import com.arcalinki.ai.repository.PromptVariableRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class UpdateCommonPromptVariablesService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val promptSpecRepository: PromptSpecRepository,
    private val promptVariableRepository: PromptVariableRepository,
) {
    suspend fun updateCommonPromptVariables(
        loginId: Long,
        request: UpdateCommonPromptVariablesRequest,
    ): CommonPromptVariablesResponse =
        tx.required {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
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
