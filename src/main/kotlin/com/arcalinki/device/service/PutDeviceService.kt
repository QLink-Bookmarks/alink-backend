package com.arcalinki.device.service

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.device.domain.DevicePlatform
import com.arcalinki.device.domain.DeviceToken
import com.arcalinki.device.dto.PutDeviceRequest
import com.arcalinki.device.dto.PutDeviceResponse
import com.arcalinki.device.repository.DeviceTokenRepository
import com.arcalinki.user.repository.UserRepository

class PutDeviceService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val deviceTokenRepository: DeviceTokenRepository,
) {
    suspend fun putDevice(
        loginId: Long,
        request: PutDeviceRequest,
    ): PutDeviceResponse =
        tx.required {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.USER_NOT_FOUND)

            val deviceToken =
                deviceTokenRepository
                    .findByToken(request.token)
                    ?.let { deviceTokenRepository.update(it.changeOwner(loginId)) }
                    ?: DeviceToken(
                        userId = loginId,
                        platform = DevicePlatform.fromName(request.platform),
                        token = request.token,
                    ).let { deviceTokenRepository.insert(it) }

            PutDeviceResponse(id = deviceToken.id!!)
        }
}
