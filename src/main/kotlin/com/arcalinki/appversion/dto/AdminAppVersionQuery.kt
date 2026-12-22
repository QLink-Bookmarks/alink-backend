package com.arcalinki.appversion.dto

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.repository.table.AppVersions
import org.jetbrains.exposed.v1.core.ResultRow

data class AdminAppVersionQuery(
    val platform: AppPlatform,
    val latestVersion: String,
    val minimumVersion: String?,
    val storeUrl: String,
)

fun ResultRow.toAdminAppVersionQuery(): AdminAppVersionQuery =
    AdminAppVersionQuery(
        platform = this[AppVersions.platform],
        latestVersion = this[AppVersions.latestVersion],
        minimumVersion = this[AppVersions.minimumVersion],
        storeUrl = this[AppVersions.storeUrl],
    )
