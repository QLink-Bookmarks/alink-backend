package com.arcalinki.appversion.repository

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import com.arcalinki.appversion.dto.AdminAppVersionQuery
import com.arcalinki.appversion.dto.AppVersionQuery
import com.arcalinki.appversion.dto.toAdminAppVersionQuery
import com.arcalinki.appversion.dto.toAppVersionQuery
import com.arcalinki.appversion.repository.table.AppVersions
import com.arcalinki.appversion.repository.table.fromDomain
import org.jetbrains.exposed.v1.core.QueryParameter
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isDistinctFrom
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.upsert
import kotlin.time.Instant

class DbAppVersionRepository : AppVersionRepository {
    override suspend fun findQuery(platform: AppPlatform): AppVersionQuery? =
        AppVersions
            .select(AppVersions.latestVersion, AppVersions.minimumVersion, AppVersions.storeUrl)
            .where { AppVersions.platform eq platform }
            .singleOrNull()
            ?.toAppVersionQuery()

    override suspend fun findListQueries(): List<AdminAppVersionQuery> =
        AppVersions
            .select(AppVersions.platform, AppVersions.latestVersion, AppVersions.minimumVersion, AppVersions.storeUrl)
            .orderBy(AppVersions.platform to SortOrder.ASC)
            .map { it.toAdminAppVersionQuery() }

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
