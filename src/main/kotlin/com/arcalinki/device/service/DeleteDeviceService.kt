package com.arcalinki.device.service

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.device.repository.DeviceTokenRepository
import com.arcalinki.user.repository.UserRepository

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
