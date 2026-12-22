package com.arcalinki.appversion.repository

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.dto.AppVersionQuery

interface AppVersionRepository {
    suspend fun findQuery(platform: AppPlatform): AppVersionQuery?
}
