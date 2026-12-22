package com.arcalinki.ai.service

import com.arcalinki.ai.dto.PromptSpecsResponse
import com.arcalinki.ai.dto.toResponse
import com.arcalinki.ai.repository.PromptSpecRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository

class GetPromptSpecsService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val promptSpecRepository: PromptSpecRepository,
) {
    suspend fun getPromptSpecs(loginId: Long): PromptSpecsResponse =
        tx.readOnly {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            PromptSpecsResponse(
                promptSpecs =
                    promptSpecRepository
                        .findRegisteredQueries()
                        .map { it.toResponse() },
            )
        }
}
