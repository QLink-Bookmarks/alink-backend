package com.qlink.ai.service

import com.qlink.ai.domain.AiPromptSpecChange
import com.qlink.ai.dto.AiPromptSpecResponse
import com.qlink.ai.dto.UpdateAiPromptSpecRequest
import com.qlink.ai.dto.toAiPromptSpecResponse
import com.qlink.ai.dto.toDomainInput
import com.qlink.ai.repository.AiCommonPromptVariablesRepository
import com.qlink.ai.repository.AiPromptSpecChangeRepository
import com.qlink.ai.repository.AiPromptSpecRepository
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.transaction.TransactionRunner
import kotlin.time.Clock

class UpdateAiPromptSpecService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val aiPromptSpecRepository: AiPromptSpecRepository,
    private val aiCommonPromptVariablesRepository: AiCommonPromptVariablesRepository,
    private val aiPromptSpecChangeRepository: AiPromptSpecChangeRepository,
) {
    suspend fun updatePromptSpec(
        loginId: Long,
        id: Long,
        request: UpdateAiPromptSpecRequest,
    ): AiPromptSpecResponse =
        tx.required {
            adminValidator.validate(loginId)
            aiPromptSpecRepository.lockAllForUpdate()
            val spec = aiPromptSpecRepository.findById(id) ?: throw BusinessException(ErrorCode.AI_ADMIN_PROMPT_SPEC_NOT_FOUND)
            val common = aiCommonPromptVariablesRepository.find() ?: throw BusinessException(ErrorCode.COMMON_INTERNAL_SERVER_ERROR)
            val saved =
                aiPromptSpecRepository.update(
                    spec.update(
                        systemPrompt = request.systemPrompt,
                        userPromptTemplate = request.userPromptTemplate,
                        variables = request.variables.map { it.toDomainInput() },
                        outputFields = request.outputFields.map { it.toDomainInput() },
                        commonVariableNames = common.variableNames(),
                        now = Clock.System.now(),
                    ),
                )
            aiPromptSpecChangeRepository.insert(
                AiPromptSpecChange(
                    adminId = loginId,
                    changedAt = saved.updatedAt,
                    promptSpecId = saved.id,
                    systemPrompt = saved.systemPrompt,
                    userPromptTemplate = saved.userPromptTemplate,
                    variables = saved.variables,
                    outputFields = saved.outputFields,
                ),
            )
            toAiPromptSpecResponse(
                id = saved.id,
                type = saved.type,
                systemPrompt = saved.systemPrompt,
                userPromptTemplate = saved.userPromptTemplate,
                variables = saved.variables,
                outputFields = saved.outputFields,
                updatedAt = saved.updatedAt,
            )
        }
}
