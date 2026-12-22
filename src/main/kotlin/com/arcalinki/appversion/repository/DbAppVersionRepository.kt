package com.arcalinki.appversion.repository

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import com.arcalinki.appversion.repository.table.AppVersions
import com.arcalinki.appversion.repository.table.toAppVersionDomain
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll

class DbAppVersionRepository : AppVersionRepository {
    override suspend fun findByPlatform(platform: AppPlatform): AppVersion? =
        AppVersions
            .selectAll()
            .where { AppVersions.platform eq platform }
            .singleOrNull()
            ?.toAppVersionDomain()
}
