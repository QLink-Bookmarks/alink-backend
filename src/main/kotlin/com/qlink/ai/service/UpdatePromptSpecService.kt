package com.qlink.ai.service

import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.dto.PromptSpecResponse
import com.qlink.ai.dto.UpdatePromptSpecRequest
import com.qlink.ai.dto.toDomainInput
import com.qlink.ai.dto.toPromptSpecResponse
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
            promptSpecRepository.lockForSave()
            val provider = aiProviderRepository.findById(providerId) ?: throw BusinessException(ErrorCode.AI_ADMIN_PROMPT_SPEC_NOT_FOUND)
            val spec =
                PromptSpec.create(
                    providerId = providerId,
                    type = provider.type,
                    systemPrompt = request.systemPrompt,
                    userPromptTemplate = request.userPromptTemplate,
                    variables = request.variables.map { it.toDomainInput() },
                    outputFields = request.outputFields.map { it.toDomainInput() },
                    commonVariableNames = promptVariableRepository.findCommonVariables().map { it.name }.toSet(),
                    now = Clock.System.now(),
                )
            val updatedAt = promptSpecRepository.save(spec = spec, adminId = loginId)
            promptVariableRepository.replace(
                providerId = providerId,
                variables = spec.variables,
                updatedAt = updatedAt,
                adminId = loginId,
            )
            promptSpecOutputFieldRepository.replace(
                providerId = providerId,
                fields = spec.outputFields,
                updatedAt = updatedAt,
                adminId = loginId,
            )
            toPromptSpecResponse(
                providerId = providerId,
                type = provider.type,
                systemPrompt = spec.systemPrompt,
                userPromptTemplate = spec.userPromptTemplate,
                variables = spec.variables,
                outputFields = spec.outputFields,
                updatedAt = updatedAt,
            )
        }
}
