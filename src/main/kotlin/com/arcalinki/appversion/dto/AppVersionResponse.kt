package com.arcalinki.appversion.dto

import com.arcalinki.appversion.domain.AppPlatform
import kotlinx.serialization.Serializable

@Serializable
data class AppVersionResponse(
    val platform: AppPlatform,
    val latestVersion: String,
    val minimumVersion: String?,
    val storeUrl: String,
)
