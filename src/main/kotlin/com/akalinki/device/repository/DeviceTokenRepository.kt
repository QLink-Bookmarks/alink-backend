package com.akalinki.device.repository

import com.akalinki.device.domain.DeviceToken

interface DeviceTokenRepository {
    suspend fun insert(deviceToken: DeviceToken): DeviceToken

    suspend fun update(deviceToken: DeviceToken): DeviceToken

    suspend fun findByToken(token: String): DeviceToken?

    suspend fun findAllByUserId(userId: Long): List<DeviceToken>

    suspend fun findAllByUserIds(userIds: List<Long>): List<DeviceToken>

    suspend fun deleteByToken(token: String)
}
