package com.arcalinki.appversion.repository

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import com.arcalinki.appversion.dto.AdminAppVersionQuery
import com.arcalinki.appversion.dto.AppVersionQuery
import kotlin.time.Instant

interface AppVersionRepository {
    suspend fun findQuery(platform: AppPlatform): AppVersionQuery?

    suspend fun findListQueries(): List<AdminAppVersionQuery>

    suspend fun upsert(
        appVersion: AppVersion,
        now: Instant,
    )
}
