package com.arcalinki.appversion.dto

import kotlinx.serialization.Serializable

@Serializable
data class AppVersionResponse(
    val latestVersion: String,
    val minimumVersion: String?,
    val storeUrl: String,
)
