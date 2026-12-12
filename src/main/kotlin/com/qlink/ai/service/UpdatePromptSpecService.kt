package com.qlink.ai.service

import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.PromptSpecType
import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.domain.service.PromptSpecDomainService
import com.qlink.ai.dto.PromptSpecResponse
import com.qlink.ai.dto.UpdatePromptSpecRequest
import com.qlink.ai.dto.toResponse
import com.qlink.ai.repository.AiProviderRepository
import com.qlink.ai.repository.PromptSpecOutputFieldRepository
import com.qlink.ai.repository.PromptSpecRepository
import com.qlink.ai.repository.PromptVariableRepository
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.transaction.TransactionRunner
import kotlin.time.Clock

class UpdatePromptSpecService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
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
            adminValidator.validate(loginId)
            aiProviderRepository.findById(providerId) ?: throw BusinessException(ErrorCode.AI_ADMIN_PROMPT_SPEC_NOT_FOUND)
            val commonVariables = promptVariableRepository.findCommonVariables()
            val now = Clock.System.now()
            val system = PromptSpec.create(providerId = providerId, type = PromptSpecType.SYSTEM, content = request.systemPrompt, now = now)
            val user =
                PromptSpec.create(
                    providerId = providerId,
                    type = PromptSpecType.USER,
                    content = request.userPromptTemplate,
                    now = now,
                )
            val variables =
                request.variables.map {
                    PromptVariable.create(providerId = providerId, name = it.name, value = it.value, now = now)
                }
            PromptSpecDomainService.validateVariables(variables)
            PromptSpecDomainService.validateProviderPrompts(
                systemPrompt = system,
                userPrompt = user,
                variables = variables,
                commonVariables = commonVariables,
            )
            val outputFields =
                request.outputFields.map {
                    PromptSpecOutputField.create(providerId = providerId, field = it.field, description = it.description, now = now)
                }
            PromptSpecDomainService.validateOutputFields(outputFields)
            val promptsToSave =
                listOf(system, user).mapNotNull { requested ->
                    val current = promptSpecRepository.findByProviderIdAndType(providerId = providerId, type = requested.type)
                    if (current == null) requested else current.update(requested)
                }
            val currentVariables = promptVariableRepository.findByProviderId(providerId)
            val currentFields = promptSpecOutputFieldRepository.findByProviderId(providerId).associateBy { it.field }
            val fieldsToSave =
                outputFields.sortedBy { it.field }.mapNotNull { requested ->
                    val current = currentFields[requested.field]
                    if (current == null) requested else current.update(requested)
                }
            promptsToSave.forEach { promptSpecRepository.save(spec = it, adminId = loginId) }
            promptVariableRepository.deleteByNames(
                providerId = providerId,
                names = PromptVariable.removedNames(current = currentVariables, requested = variables),
                updatedAt = now,
                adminId = loginId,
            )
            promptVariableRepository.save(
                variables = PromptVariable.rowsToSave(current = currentVariables, requested = variables),
                adminId = loginId,
            )
            promptSpecOutputFieldRepository.save(fields = fieldsToSave, adminId = loginId)
            promptSpecRepository.findRegisteredQueryByProviderId(providerId)?.toResponse()
                ?: throw BusinessException(ErrorCode.AI_ADMIN_PROMPT_SPEC_NOT_FOUND)
        }
}
