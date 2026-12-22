package com.arcalinki.ai.service

import com.arcalinki.ai.dto.CommonPromptVariablesResponse
import com.arcalinki.ai.dto.toResponse
import com.arcalinki.ai.repository.PromptVariableRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository

class GetCommonPromptVariablesService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val promptVariableRepository: PromptVariableRepository,
) {
    suspend fun getCommonPromptVariables(loginId: Long): CommonPromptVariablesResponse =
        tx.readOnly {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            val common = promptVariableRepository.findCommonQuery()
            CommonPromptVariablesResponse(
                variables =
                    common.variables
                        .map { it.toResponse() },
                updatedAt = common.updatedAt,
            )
        }
}
