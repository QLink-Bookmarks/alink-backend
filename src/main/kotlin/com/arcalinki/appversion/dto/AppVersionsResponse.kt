package com.arcalinki.appversion.dto

import kotlinx.serialization.Serializable

@Serializable
data class AppVersionsResponse(
    val appVersions: List<AppVersionResponse>,
)
