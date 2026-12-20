package com.arcalinki.user.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.dto.UpdateMyAgreementsRequest
import com.arcalinki.user.repository.UserRepository

class UpdateMyAgreementsService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
) {
    suspend fun updateMyAgreements(
        loginId: Long,
        request: UpdateMyAgreementsRequest,
    ) {
        tx.required {
            val user = userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)

            userRepository.update(
                user.changeAgreements(
                    allowsPrivacy = request.allowsPrivacy,
                    allowsAiUsage = request.allowsAiUsage,
                ),
            )
        }
    }
}
