package com.arcalinki.appversion.dto

import com.arcalinki.appversion.repository.table.AppVersions
import org.jetbrains.exposed.v1.core.ResultRow

data class AppVersionQuery(
    val latestVersion: String,
    val minimumVersion: String?,
    val storeUrl: String,
)

fun ResultRow.toAppVersionQuery(): AppVersionQuery =
    AppVersionQuery(
        latestVersion = this[AppVersions.latestVersion],
        minimumVersion = this[AppVersions.minimumVersion],
        storeUrl = this[AppVersions.storeUrl],
    )
