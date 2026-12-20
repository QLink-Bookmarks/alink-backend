package com.akalinki.device.service

import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.device.domain.DevicePlatform
import com.akalinki.device.domain.DeviceToken
import com.akalinki.device.dto.PutDeviceRequest
import com.akalinki.device.dto.PutDeviceResponse
import com.akalinki.device.repository.DeviceTokenRepository
import com.akalinki.user.repository.UserRepository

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
