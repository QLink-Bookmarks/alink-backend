package com.akalinki.device.service

import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.device.repository.DeviceTokenRepository
import com.akalinki.user.repository.UserRepository

class DeleteDeviceService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val deviceTokenRepository: DeviceTokenRepository,
) {
    suspend fun deleteDevice(
        loginId: Long,
        token: String,
    ) {
        tx.required {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.USER_NOT_FOUND)

            deviceTokenRepository
                .findByToken(token)
                ?.also { it.validateOwner(loginId) }
                ?.let { deviceTokenRepository.deleteByToken(token) }
        }
    }
}
