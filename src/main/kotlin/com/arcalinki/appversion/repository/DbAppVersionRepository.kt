package com.arcalinki.appversion.repository

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import com.arcalinki.appversion.repository.table.AppVersions
import com.arcalinki.appversion.repository.table.fromDomain
import com.arcalinki.appversion.repository.table.fromDomainForInsert
import com.arcalinki.appversion.repository.table.toAppVersionDomain
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import kotlin.time.Instant

class DbAppVersionRepository : AppVersionRepository {
    override suspend fun findByPlatform(platform: AppPlatform): AppVersion? =
        AppVersions
            .selectAll()
            .where { AppVersions.platform eq platform }
            .singleOrNull()
            ?.toAppVersionDomain()

    override suspend fun findAll(): List<AppVersion> =
        AppVersions
            .selectAll()
            .orderBy(AppVersions.platform to SortOrder.ASC)
            .map { it.toAppVersionDomain() }

    override suspend fun insert(
        appVersion: AppVersion,
        now: Instant,
    ) {
        AppVersions.insert {
            it.fromDomainForInsert(appVersion = appVersion, now = now)
        }
    }

    override suspend fun update(
        appVersion: AppVersion,
        now: Instant,
    ) {
        AppVersions.update(where = { AppVersions.platform eq appVersion.platform }) {
            it.fromDomain(appVersion = appVersion, now = now)
        }
    }
}
