package com.arcalinki.appversion.repository

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import kotlin.time.Instant

interface AppVersionRepository {
    suspend fun findByPlatform(platform: AppPlatform): AppVersion?

    suspend fun findAll(): List<AppVersion>

    suspend fun insert(
        appVersion: AppVersion,
        now: Instant,
    )

    suspend fun update(
        appVersion: AppVersion,
        now: Instant,
    )
}
