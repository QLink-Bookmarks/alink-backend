package com.arcalinki.appversion.repository

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.dto.AppVersionQuery
import com.arcalinki.appversion.dto.toAppVersionQuery
import com.arcalinki.appversion.repository.table.AppVersions
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.select

class DbAppVersionRepository : AppVersionRepository {
    override suspend fun findQuery(platform: AppPlatform): AppVersionQuery? =
        AppVersions
            .select(AppVersions.latestVersion, AppVersions.minimumVersion, AppVersions.storeUrl)
            .where { AppVersions.platform eq platform }
            .singleOrNull()
            ?.toAppVersionQuery()
}
