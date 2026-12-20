package com.arcalinki.device.repository

import com.arcalinki.device.domain.DeviceToken
import com.arcalinki.device.repository.table.DeviceTokens
import com.arcalinki.device.repository.table.fromDomain
import com.arcalinki.device.repository.table.refreshDeviceTokenUpdatedAt
import com.arcalinki.device.repository.table.toDeviceTokenDomain
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.updateReturning

class DbDeviceTokenRepository : DeviceTokenRepository {
    override suspend fun insert(deviceToken: DeviceToken): DeviceToken =
        DeviceTokens
            .insertReturning {
                it.fromDomain(deviceToken)
            }.single()
            .toDeviceTokenDomain()

    override suspend fun update(deviceToken: DeviceToken): DeviceToken =
        DeviceTokens
            .updateReturning(where = { DeviceTokens.id eq deviceToken.id!! }) {
                it.fromDomain(deviceToken)
                it.refreshDeviceTokenUpdatedAt()
            }.single()
            .toDeviceTokenDomain()

    override suspend fun findByToken(token: String): DeviceToken? =
        DeviceTokens
            .selectAll()
            .where { DeviceTokens.token eq token }
            .singleOrNull()
            ?.toDeviceTokenDomain()

    override suspend fun findAllByUserId(userId: Long): List<DeviceToken> =
        DeviceTokens
            .selectAll()
            .where { DeviceTokens.userId eq userId }
            .orderBy(DeviceTokens.id to SortOrder.ASC)
            .map { it.toDeviceTokenDomain() }

    override suspend fun findAllByUserIds(userIds: List<Long>): List<DeviceToken> {
        if (userIds.isEmpty()) return emptyList()

        return DeviceTokens
            .selectAll()
            .where { DeviceTokens.userId inList userIds }
            .orderBy(DeviceTokens.id to SortOrder.ASC)
            .map { it.toDeviceTokenDomain() }
    }

    override suspend fun deleteByToken(token: String) {
        DeviceTokens.deleteWhere { DeviceTokens.token eq token }
    }
}
