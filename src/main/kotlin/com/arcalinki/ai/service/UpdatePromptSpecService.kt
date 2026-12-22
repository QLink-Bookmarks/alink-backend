package com.arcalinki.ai.service

import com.arcalinki.ai.domain.PromptSpec
import com.arcalinki.ai.domain.PromptSpecOutputField
import com.arcalinki.ai.domain.PromptSpecType
import com.arcalinki.ai.domain.PromptVariable
import com.arcalinki.ai.domain.service.PromptSpecDomainService
import com.arcalinki.ai.dto.PromptSpecResponse
import com.arcalinki.ai.dto.UpdatePromptSpecRequest
import com.arcalinki.ai.dto.toResponse
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.PromptSpecOutputFieldRepository
import com.arcalinki.ai.repository.PromptSpecRepository
import com.arcalinki.ai.repository.PromptVariableRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class UpdatePromptSpecService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val promptSpecRepository: PromptSpecRepository,
    private val promptVariableRepository: PromptVariableRepository,
    private val promptSpecOutputFieldRepository: PromptSpecOutputFieldRepository,
) {
    suspend fun updatePromptSpec(
        loginId: Long,
        providerId: Long,
        request: UpdatePromptSpecRequest,
    ): PromptSpecResponse =
        tx.required {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            aiProviderRepository.findById(providerId)
                ?: throw BusinessException(ErrorCode.AI_ADMIN_PROMPT_SPEC_NOT_FOUND)
            val currentSystem =
                promptSpecRepository.findByProviderIdAndType(
                    providerId = providerId,
                    type = PromptSpecType.SYSTEM,
                )
            val currentUser =
                promptSpecRepository.findByProviderIdAndType(
                    providerId = providerId,
                    type = PromptSpecType.USER,
                )
            val currentVariables =
                promptVariableRepository
                    .findByProviderId(providerId)
                    .associateBy { it.name }
            val currentFields =
                promptSpecOutputFieldRepository
                    .findByProviderId(providerId)
                    .associateBy { it.field }
            val commonVariables = promptVariableRepository.findCommonVariables()
            val now =
                Clock.System
                    .now()
            val systemContent = request.systemPrompt
            val userContent = request.userPromptTemplate
            val system =
                currentSystem?.changeContent(content = systemContent, now = now)
                    ?: PromptSpec.create(
                        providerId = providerId,
                        type = PromptSpecType.SYSTEM,
                        content = systemContent,
                        now = now,
                    )
            val userPrompt =
                currentUser?.changeContent(content = userContent, now = now)
                    ?: PromptSpec.create(
                        providerId = providerId,
                        type = PromptSpecType.USER,
                        content = userContent,
                        now = now,
                    )
            val variables =
                request.variables.map {
                    currentVariables[it.name]?.changeValue(value = it.value, now = now)
                        ?: PromptVariable.create(providerId = providerId, name = it.name, value = it.value, now = now)
                }
            PromptSpecDomainService.validateVariables(variables)
            PromptSpecDomainService.validateProviderPrompts(
                systemPrompt = system,
                userPrompt = userPrompt,
                variables = variables,
                commonVariables = commonVariables,
            )
            val outputFields =
                request.outputFields.map {
                    currentFields[it.field]?.changeDescription(description = it.description, now = now)
                        ?: PromptSpecOutputField.create(
                            providerId = providerId,
                            field = it.field,
                            description = it.description,
                            now = now,
                        )
                }
            PromptSpecDomainService.validateOutputFields(outputFields)
            persistPrompt(current = currentSystem, prompt = system, adminId = loginId)
            persistPrompt(current = currentUser, prompt = userPrompt, adminId = loginId)
            val removedNames =
                currentVariables.keys -
                    variables
                        .map { it.name }
                        .toSet()
            promptVariableRepository.delete(
                providerId = providerId,
                names = removedNames,
                updatedAt = now,
                adminId = loginId,
            )
            variables.forEach { variable ->
                when (currentVariables[variable.name]) {
                    null -> promptVariableRepository.insert(variable = variable, adminId = loginId)
                    variable -> Unit
                    else -> promptVariableRepository.update(variable = variable, adminId = loginId)
                }
            }
            outputFields.sortedBy { it.field }.forEach { field ->
                when (currentFields[field.field]) {
                    null -> promptSpecOutputFieldRepository.insert(field = field, adminId = loginId)
                    field -> Unit
                    else -> promptSpecOutputFieldRepository.update(field = field, adminId = loginId)
                }
            }
            promptSpecRepository
                .findRegisteredQueryByProviderId(providerId)
                ?.toResponse()
                ?: throw BusinessException(ErrorCode.AI_ADMIN_PROMPT_SPEC_NOT_FOUND)
        }

    private suspend fun persistPrompt(
        current: PromptSpec?,
        prompt: PromptSpec,
        adminId: Long,
    ) {
        when (current) {
            null -> promptSpecRepository.insert(spec = prompt, adminId = adminId)
            prompt -> Unit
            else -> promptSpecRepository.update(spec = prompt, adminId = adminId)
        }
    }
}
