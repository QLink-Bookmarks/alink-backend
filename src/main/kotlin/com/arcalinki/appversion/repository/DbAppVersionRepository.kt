package com.arcalinki.appversion.repository

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import com.arcalinki.appversion.repository.table.AppVersions
import com.arcalinki.appversion.repository.table.fromDomain
import com.arcalinki.appversion.repository.table.toAppVersionDomain
import org.jetbrains.exposed.v1.core.QueryParameter
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isDistinctFrom
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.upsert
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

    override suspend fun upsert(
        appVersion: AppVersion,
        now: Instant,
    ) {
        AppVersions.upsert(
            AppVersions.platform,
            onUpdateExclude = listOf(AppVersions.createdAt),
            where = {
                val minimumVersion =
                    QueryParameter(
                        value = appVersion.versions.minimumVersion,
                        columnType = AppVersions.minimumVersion.columnType,
                    )
                (AppVersions.latestVersion isDistinctFrom appVersion.versions.latestVersion) or
                    (AppVersions.minimumVersion isDistinctFrom minimumVersion) or
                    (AppVersions.storeUrl isDistinctFrom appVersion.storeUrl)
            },
        ) {
            it.fromDomain(appVersion = appVersion, now = now)
        }
    }
}
