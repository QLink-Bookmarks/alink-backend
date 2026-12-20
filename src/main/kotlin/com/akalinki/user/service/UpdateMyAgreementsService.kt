package com.akalinki.user.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.user.dto.UpdateMyAgreementsRequest
import com.akalinki.user.repository.UserRepository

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
