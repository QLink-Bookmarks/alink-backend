package com.arcalinki.appversion.repository

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion

interface AppVersionRepository {
    suspend fun findByPlatform(platform: AppPlatform): AppVersion?
}
