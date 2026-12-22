package com.arcalinki.appversion.dto

import kotlinx.serialization.Serializable

@Serializable
data class PutAppVersionRequest(
    val latestVersion: String,
    val minimumVersion: String? = null,
    val storeUrl: String,
)
